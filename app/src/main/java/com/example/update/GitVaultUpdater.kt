package com.example.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Checks the public GitHub Releases feed and opens Android's trusted package
 * installer when a newer APK is available. Android still requires user approval.
 */
class GitVaultUpdater(private val context: Context) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun checkAndInstallIfAvailable(): String? = withContext(Dispatchers.IO) {
        val currentVersion = currentVersionCode()
        val request = Request.Builder()
            .url(RELEASE_URL)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .get()
            .build()

        val release = client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                if (response.code == 404) return@withContext null
                throw IllegalStateException("GitHub sürüm kontrolü başarısız: HTTP ${response.code}")
            }
            JSONObject(body)
        }

        val tag = release.optString("tag_name")
        val latestVersion = tag.removePrefix("v").toLongOrNull() ?: return@withContext null
        if (latestVersion <= currentVersion) return@withContext null

        val assets = release.optJSONArray("assets") ?: return@withContext null
        var downloadUrl: String? = null
        for (index in 0 until assets.length()) {
            val asset = assets.optJSONObject(index) ?: continue
            val name = asset.optString("name")
            if (name.endsWith(".apk", ignoreCase = true)) {
                downloadUrl = asset.optString("browser_download_url").takeIf { it.startsWith("https://") }
                if (downloadUrl != null) break
            }
        }
        val apkUrl = downloadUrl ?: return@withContext null

        val updateDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val apkFile = File(updateDir, "gitvault-update.apk")
        val downloadRequest = Request.Builder().url(apkUrl).get().build()
        client.newCall(downloadRequest).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Güncelleme indirilemedi: HTTP ${response.code}")
            }
            val body = response.body ?: throw IllegalStateException("APK dosyası boş.")
            body.byteStream().use { input ->
                apkFile.outputStream().use { output -> input.copyTo(output) }
            }
        }
        if (!apkFile.exists() || apkFile.length() < 1_000_000L) {
            apkFile.delete()
            throw IllegalStateException("İndirilen APK doğrulanamadı veya eksik.")
        }

        withContext(Dispatchers.Main) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                !context.packageManager.canRequestPackageInstalls()
            ) {
                val settingsIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(settingsIntent)
                return@withContext "Yeni sürüm indirildi. GitVault için APK yükleme iznini verip uygulamayı yeniden açın."
            }

            val apkUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(installIntent)
        }
        "GitVault v$latestVersion indirildi. Android kurulum ekranından güncellemeyi onaylayın."
    }

    private fun currentVersionCode(): Long {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
    }

    private companion object {
        const val RELEASE_URL = "https://api.github.com/repos/cengiz718/Yay-n/releases/latest"
    }
}
