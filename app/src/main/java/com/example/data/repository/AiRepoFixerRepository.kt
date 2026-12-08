package com.example.data.repository

import android.util.Log
import com.example.data.model.AiDetectedFix
import com.example.data.model.FixSeverity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

data class AiScanResult(val overallSummaryTr: String, val fixes: List<AiDetectedFix>)

class AiRepoFixerRepository {
    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun analyzeAndGenerateFixes(
        targetName: String,
        files: List<RepoSourceFile>,
        userGoalTr: String = "",
        apiKey: String
    ): Result<AiScanResult> {
        if (files.isEmpty()) return Result.failure(IllegalArgumentException("Analiz edilecek kod dosyası bulunamadı."))
        if (apiKey.isBlank()) return Result.failure(IllegalStateException("YZ Onarım için Ayarlar bölümüne OpenAI API anahtarınızı girin."))
        return try {
            val prompt = buildString {
                appendLine("Hedef proje: $targetName")
                if (userGoalTr.isNotBlank()) appendLine("Kullanıcı hedefi: $userGoalTr")
                appendLine("Kodları kıdemli yazılım mühendisi gibi incele. Yalnızca gerçek hataları düzelt.")
                appendLine("SADECE JSON döndür: {\"overallSummaryTr\":\"...\",\"fixes\":[{\"filePath\":\"...\",\"severity\":\"HIGH\",\"issueTitle\":\"...\",\"explanationTr\":\"...\",\"originalSnippet\":\"...\",\"fixedFullContent\":\"dosyanın eksiksiz yeni içeriği\",\"commitMessage\":\"...\"}]}")
                var chars = 0
                files.forEach { file ->
                    val content = file.content.take(12_000)
                    if (chars + content.length <= 42_000) {
                        appendLine("\n=== FILE: ${file.path} ===")
                        appendLine(content)
                        chars += content.length
                    }
                }
            }
            val body = JSONObject().apply {
                put("model", "gpt-4o-mini")
                put("temperature", 0.1)
                put("response_format", JSONObject().put("type", "json_object"))
                put("messages", JSONArray().put(
                    JSONObject().put("role", "system").put("content",
                        "Sen kıdemli bir yazılım mühendisi ve güvenli kod onarım uzmanısın. Açıklamalar Türkçe olsun. fixedFullContent her dosyanın eksiksiz içeriğini taşımalı; sorun yoksa fixes boş dizi olsun.")
                ).put(JSONObject().put("role", "user").put("content", prompt)))
            }
            val request = Request.Builder()
                .url("https://api.openai.com/v1/chat/completions")
                .header("Authorization", "Bearer ${apiKey.trim()}")
                .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            val raw = withContext(Dispatchers.IO) {
                client.newCall(request).execute().use { response ->
                    val text = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val detail = runCatching { JSONObject(text).optJSONObject("error")?.optString("message") }.getOrNull()
                        throw IllegalStateException(detail?.takeIf { it.isNotBlank() } ?: "OpenAI API isteği başarısız: HTTP ${response.code}")
                    }
                    val root = JSONObject(text)
                    root.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")?.optString("content").orEmpty()
                }
            }
            val json = JSONObject(raw)
            val fixes = mutableListOf<AiDetectedFix>()
            val array = json.optJSONArray("fixes") ?: JSONArray()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val path = obj.optString("filePath").trim()
                val fixed = obj.optString("fixedFullContent")
                if (path.isBlank() || fixed.isBlank()) continue
                fixes += AiDetectedFix(
                    id = UUID.randomUUID().toString(),
                    filePath = path,
                    severity = FixSeverity.fromRaw(obj.optString("severity")),
                    issueTitle = obj.optString("issueTitle", "Kod hatası tespit edildi"),
                    explanationTr = obj.optString("explanationTr", "Otomatik düzeltme hazırlandı."),
                    originalSnippet = obj.optString("originalSnippet", ""),
                    fixedFullContent = fixed,
                    commitMessage = obj.optString("commitMessage", "fix: otomatik kod düzeltmesi")
                )
            }
            Result.success(AiScanResult(json.optString("overallSummaryTr", "Kod taraması tamamlandı."), fixes))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("AiRepoFixerRepo", "OpenAI code scan failed", e)
            Result.failure(Exception(e.localizedMessage ?: "YZ kod analizi başarısız oldu."))
        }
    }
}
