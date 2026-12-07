package com.example.data.repository

import android.util.Log
import com.example.data.model.AiDetectedFix
import com.example.data.model.FixSeverity
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.UUID

data class AiScanResult(
    val overallSummaryTr: String,
    val fixes: List<AiDetectedFix>
)

class AiRepoFixerRepository {

    private val fixesSchema = Schema.obj(
        properties = mapOf(
            "overallSummaryTr" to Schema.string(
                description = "Türkçe genel analiz özeti (1-2 cümle)."
            ),
            "fixes" to Schema.array(
                description = "Tespit edilen hatalar ve tam düzeltilmiş dosya içerikleri.",
                items = Schema.obj(
                    properties = mapOf(
                        "filePath" to Schema.string(description = "Hatanın bulunduğu dosya yolu."),
                        "severity" to Schema.enumeration(
                            values = listOf("CRITICAL", "HIGH", "MEDIUM", "LOW"),
                            description = "Hata ciddiyeti."
                        ),
                        "issueTitle" to Schema.string(description = "Türkçe kısa hata başlığı."),
                        "explanationTr" to Schema.string(
                            description = "Türkçe kök neden ve yapılan düzeltme açıklaması."
                        ),
                        "originalSnippet" to Schema.string(
                            description = "Hatalı kod parçası (1-6 satır)."
                        ),
                        "fixedFullContent" to Schema.string(
                            description = "Dosyanın hatadan tamamen arındırılmış tam ve çalışır yeni içeriği."
                        ),
                        "commitMessage" to Schema.string(
                            description = "Türkçe kısa ve net Git commit mesajı."
                        )
                    )
                )
            )
        )
    )

    private val systemPrompt = content {
        text(
            """
            Sen kıdemli bir yazılım mühendisi ve otomatik kod onarım uzmanısın.
            Görevin: Verilen GitHub deposu veya ZIP arşivi dosyalarındaki gerçek sözdizimi hatalarını,
            mantık/null-safety buglarını, güvenlik açıklarını, kaynak sızıntılarını ve yapılandırma
            hatalarını tespit etmek ve her hatalı dosya için doğrudan commit edilebilecek TAM düzeltilmiş
            dosya içeriğini ('fixedFullContent') üretmektir.

            Kurallar:
            1. Tüm açıklamalar, başlıklar ve commit mesajları akıcı ve doğal TÜRKÇE olmalıdır.
            2. 'fixedFullContent' alanı kısaltma ('// ...') içermemeli, dosyanın tam düzeltilmiş halini vermelidir.
            3. Dosyada gerçek bir hata yoksa gereksiz değişiklik önerme; sorun yoksa 'fixes' listesini boş bırak ve bunu özetle.
            """.trimIndent()
        )
    }

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = fixesSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
        )
    }

    suspend fun analyzeAndGenerateFixes(
        targetName: String,
        files: List<RepoSourceFile>,
        userGoalTr: String = ""
    ): Result<AiScanResult> {
        if (files.isEmpty()) {
            return Result.failure(IllegalArgumentException("Analiz edilecek metin/kod dosyası bulunamadı."))
        }

        val boundedPrompt = buildString {
            appendLine("Hedef Proje: $targetName")
            if (userGoalTr.isNotBlank()) {
                appendLine("Kullanıcı Notu: $userGoalTr")
            }
            appendLine("Lütfen aşağıdaki dosyaları analiz et ve bulduğun hatalar için otomatik düzeltmeler üret:")
            appendLine()
            var totalChars = 0
            for (file in files) {
                val contentSlice = file.content.take(14_000)
                if (totalChars + contentSlice.length > 48_000) break
                appendLine("=== DOSYA: ${file.path} ===")
                appendLine(contentSlice)
                appendLine("=== DOSYA SONU ===")
                appendLine()
                totalChars += contentSlice.length
            }
        }

        return try {
            val rawJson = runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(boundedPrompt).collect { chunk ->
                    val text = chunk.text
                    if (!text.isNullOrEmpty()) {
                        buffer.append(text)
                    }
                }
                buffer.toString()
            }

            if (rawJson.isBlank()) {
                return Result.failure(IllegalStateException("Yapay zeka boş yanıt döndürdü."))
            }

            val root = JSONObject(rawJson)
            val summary = root.optString("overallSummaryTr", "Kod taraması tamamlandı.")
            val fixesArr = root.optJSONArray("fixes")
            val parsedFixes = mutableListOf<AiDetectedFix>()

            if (fixesArr != null) {
                for (i in 0 until fixesArr.length()) {
                    val obj = fixesArr.optJSONObject(i) ?: continue
                    val filePath = obj.optString("filePath").trim()
                    val fixedContent = obj.optString("fixedFullContent")
                    if (filePath.isBlank() || fixedContent.isBlank()) continue

                    parsedFixes.add(
                        AiDetectedFix(
                            id = UUID.randomUUID().toString(),
                            filePath = filePath,
                            severity = FixSeverity.fromRaw(obj.optString("severity")),
                            issueTitle = obj.optString("issueTitle", "Kod hatası tespit edildi"),
                            explanationTr = obj.optString("explanationTr", "Otomatik düzeltme hazırlandı."),
                            originalSnippet = obj.optString("originalSnippet", ""),
                            fixedFullContent = fixedContent,
                            commitMessage = obj.optString(
                                "commitMessage",
                                "fix($filePath): yapay zeka otomatik hata düzeltmesi"
                            )
                        )
                    )
                }
            }

            Result.success(AiScanResult(overallSummaryTr = summary, fixes = parsedFixes))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI repo scan timed out after fallback", e)
            Result.failure(Exception("Yapay zeka analizi zaman aşımına uğradı. Daha az dosya seçip tekrar deneyin."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI repo scan failed", e)
            Result.failure(Exception(e.localizedMessage ?: "Yapay zeka analizi başarısız oldu."))
        }
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private companion object {
        const val TAG = "AiRepoFixerRepo"
        const val PRIMARY_TIMEOUT_MS = 25_000L
        const val FALLBACK_TIMEOUT_MS = 35_000L
        val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable", "overloaded", "high demand", "resource exhausted",
            "resource_exhausted", "quota", "rate limit", "too many requests",
            "deadline exceeded"
        )
    }
}
