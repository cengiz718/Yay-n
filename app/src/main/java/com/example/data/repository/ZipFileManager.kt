package com.example.data.repository

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.example.data.model.ZipEntryItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class LocalPickedFile(
    val fileName: String,
    val mimeType: String,
    val bytes: ByteArray
)

class ZipFileManager(private val context: Context) {

    suspend fun readZipFromUri(uri: Uri): Result<Pair<String, List<ZipEntryItem>>> =
        withContext(Dispatchers.IO) {
            try {
                val fileName = queryDisplayName(uri) ?: "arsiv.zip"
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: return@withContext Result.failure(IllegalStateException("ZIP dosyası okunamadı."))
                val entries = parseZipBytes(bytes)
                Result.success(fileName to entries)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    fun parseZipBytes(zipBytes: ByteArray): List<ZipEntryItem> {
        val list = mutableListOf<ZipEntryItem>()
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val normalized = sanitizeZipPath(entry.name)
                if (normalized != null && !entry.isDirectory) {
                    val data = zis.readBytes()
                    list.add(
                        ZipEntryItem(
                            path = normalized,
                            bytes = data,
                            isDirectory = false
                        )
                    )
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return list.sortedBy { it.path.lowercase() }
    }

    fun stripGitHubRootFolderIfUniform(entries: List<ZipEntryItem>): List<ZipEntryItem> {
        if (entries.isEmpty()) return entries
        val firstSegments = entries.mapNotNull { it.path.substringBefore('/', "").takeIf { s -> s.isNotBlank() } }
        if (firstSegments.size != entries.size) return entries
        val distinctRoots = firstSegments.distinct()
        if (distinctRoots.size != 1) return entries
        val prefix = "${distinctRoots.first()}/"
        return entries.mapNotNull { item ->
            val trimmed = item.path.removePrefix(prefix)
            if (trimmed.isBlank()) null else item.copy(path = trimmed)
        }
    }

    suspend fun readSingleFileFromUri(uri: Uri): Result<LocalPickedFile> =
        withContext(Dispatchers.IO) {
            try {
                val fileName = queryDisplayName(uri) ?: "dosya.bin"
                val mimeType = context.contentResolver.getType(uri) ?: "application/octet-stream"
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: return@withContext Result.failure(IllegalStateException("Dosya okunamadı."))
                Result.success(LocalPickedFile(fileName, mimeType, bytes))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    fun buildZipBytes(entries: List<ZipEntryItem>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            entries.filter { !it.isDirectory }.forEach { item ->
                val cleanPath = sanitizeZipPath(item.path) ?: return@forEach
                zos.putNextEntry(ZipEntry(cleanPath))
                zos.write(item.bytes)
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }

    suspend fun writeBytesToUri(uri: Uri, bytes: ByteArray): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(bytes)
                    out.flush()
                } ?: return@withContext Result.failure(IllegalStateException("Hedef dosyaya yazılamadı."))
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun exportToShareUri(fileName: String, bytes: ByteArray): Result<Uri> =
        withContext(Dispatchers.IO) {
            try {
                val safeName = fileName.replace(Regex("[^a-zA-Z0-9._\\-]"), "_")
                    .ifBlank { "gitvault_export.zip" }
                val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
                val outFile = File(exportDir, safeName)
                outFile.writeBytes(bytes)
                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    outFile
                )
                Result.success(uri)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
        }.getOrNull()
    }

    private fun sanitizeZipPath(raw: String): String? {
        val normalized = raw.replace('\\', '/').trimStart('/')
        if (normalized.isBlank()) return null
        val parts = normalized.split('/')
        if (parts.any { it == ".." || it == "." || it.isBlank() }) return null
        return parts.joinToString("/")
    }
}
