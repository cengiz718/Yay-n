package com.example.data.repository

import android.util.Log
import android.util.Xml
import com.example.core.AiProviderOption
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
import org.json.JSONTokener
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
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
        apiKey: String,
        provider: AiProviderOption = AiProviderOption.CHATGPT
    ): Result<AiScanResult> {
        if (files.isEmpty()) {
            return Result.failure(IllegalArgumentException("Analiz edilecek kod dosyası bulunamadı."))
        }

        // API anahtarı yoksa uygulama yine de güvenli, cihaz içi kontrolleri çalıştırır.
        if (apiKey.isBlank()) {
            return Result.success(runOfflineChecks(targetName, files))
        }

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
            val request = if (provider == AiProviderOption.GEMINI) {
                val body = JSONObject().put(
                    "contents", JSONArray().put(
                        JSONObject().put("role", "user").put(
                            "parts", JSONArray().put(JSONObject().put("text",
                                "Sen kıdemli bir yazılım mühendisi ve güvenli kod onarım uzmanısın. Açıklamalar Türkçe olsun. fixedFullContent her dosyanın eksiksiz yeni içeriğini taşımalı; sorun yoksa fixes boş dizi olsun. İstenen çıktı yalnızca geçerli JSON olsun.\\n\\n$prompt"
                            ))
                        )
                    )
                ).put("generationConfig", JSONObject().put("temperature", 0.1).put("responseMimeType", "application/json"))
                Request.Builder()
                    .url("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent")
                    .header("x-goog-api-key", apiKey.trim())
                    .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()
            } else {
                val body = JSONObject().apply {
                    put("model", if (provider == AiProviderOption.DEEPSEEK) "deepseek-chat" else "gpt-4o-mini")
                    put("temperature", 0.1)
                    put("response_format", JSONObject().put("type", "json_object"))
                    put("messages", JSONArray().put(
                        JSONObject().put("role", "system").put("content",
                            "Sen kıdemli bir yazılım mühendisi ve güvenli kod onarım uzmanısın. Açıklamalar Türkçe olsun. fixedFullContent her dosyanın eksiksiz yeni içeriğini taşımalı; sorun yoksa fixes boş dizi olsun.")
                    ).put(JSONObject().put("role", "user").put("content", prompt)))
                }
                val endpoint = if (provider == AiProviderOption.DEEPSEEK)
                    "https://api.deepseek.com/chat/completions" else "https://api.openai.com/v1/chat/completions"
                Request.Builder()
                    .url(endpoint)
                    .header("Authorization", "Bearer ${apiKey.trim()}")
                    .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()
            }
            val raw = withContext(Dispatchers.IO) {
                client.newCall(request).execute().use { response ->
                    val text = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val detail = runCatching {
                            JSONObject(text).optJSONObject("error")?.optString("message")
                        }.getOrNull()
                        throw IllegalStateException(
                            detail?.takeIf { it.isNotBlank() }
                                ?: "OpenAI API isteği başarısız: HTTP ${response.code}"
                        )
                    }
                    val root = JSONObject(text)
                    if (provider == AiProviderOption.GEMINI) {
                        root.optJSONArray("candidates")?.optJSONObject(0)
                            ?.optJSONObject("content")?.optJSONArray("parts")?.optJSONObject(0)
                            ?.optString("text").orEmpty()
                    } else {
                        root.optJSONArray("choices")?.optJSONObject(0)
                            ?.optJSONObject("message")?.optString("content").orEmpty()
                    }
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
            Log.e("AiRepoFixerRepo", "${provider.name} code scan failed", e)
            Result.failure(Exception(e.localizedMessage ?: "YZ kod analizi başarısız oldu."))
        }
    }

    private fun runOfflineChecks(targetName: String, files: List<RepoSourceFile>): AiScanResult {
        val fixes = mutableListOf<AiDetectedFix>()
        val warnings = mutableListOf<String>()

        files.take(100).forEach { file ->
            val content = file.content
            val lowerPath = file.path.lowercase()

            if (content.contains("<<<<<<<") || content.contains(">>>>>>>")) {
                warnings += "${file.path}: çözülmemiş Git birleştirme işaretleri bulundu."
            }

            if (lowerPath.endsWith(".json")) {
                val valid = runCatching {
                    val trimmed = content.trim()
                    require(trimmed.startsWith("{") || trimmed.startsWith("["))
                    JSONTokener(trimmed).nextValue()
                }.isSuccess
                if (!valid) warnings += "${file.path}: JSON sözdizimi kontrolünden geçemedi."
            }

            if (lowerPath.endsWith(".xml")) {
                val valid = runCatching {
                    val parser = Xml.newPullParser()
                    parser.setInput(StringReader(content))
                    while (parser.next() != XmlPullParser.END_DOCUMENT) Unit
                }.isSuccess
                if (!valid) warnings += "${file.path}: XML biçimi hatalı veya eksik olabilir."
            }

            if (lowerPath.endsWith(".yml") || lowerPath.endsWith(".yaml")) {
                if (content.lineSequence().any { it.startsWith("\t") }) {
                    warnings += "${file.path}: YAML girintisinde sekme karakteri bulundu; boşluk kullanın."
                }
            }

            val cleaned = content.replace(
                Regex("[ \\t]+(?=\\r?$)", RegexOption.MULTILINE),
                ""
            )
            if (cleaned != content && fixes.size < 30) {
                fixes += AiDetectedFix(
                    id = UUID.randomUUID().toString(),
                    filePath = file.path,
                    severity = FixSeverity.LOW,
                    issueTitle = "Satır sonu boşlukları temizlenebilir",
                    explanationTr = "Dosyada satır sonlarında gereksiz boşluklar bulundu. Bu güvenli biçim düzeltmesi uygulanabilir.",
                    originalSnippet = "Satır sonu boşlukları",
                    fixedFullContent = cleaned,
                    commitMessage = "style: satır sonu boşluklarını temizle"
                )
            }
        }

        val summary = buildString {
            appendLine("Çevrimdışı tarama tamamlandı: $targetName")
            appendLine("${files.size} dosya kontrol edildi.")
            appendLine("${warnings.size} olası sorun, ${fixes.size} güvenli biçim düzeltmesi bulundu.")
            if (warnings.isNotEmpty()) {
                appendLine()
                appendLine("Kontrol notları:")
                warnings.take(20).forEach { appendLine("• $it") }
            }
            append("API anahtarı girilmediği için yapay zekâ destekli derin kod analizi çalıştırılmadı.")
        }
    }
}
