package com.example.data.repository

import android.util.Log
import com.example.core.AiProviderOption
import com.example.data.model.GeneratedProjectFile
import com.example.data.model.GeneratedProjectResult
import com.example.data.model.ProjectTemplateType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class AiProgramStudioRepository {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val studioSystemPromptText = """
        Sen Google AI Studio, Claude Artifacts, ChatGPT Canvas ve DeepSeek Coder seviyesinde kıdemli bir yazılım mimarısın.
        Görevin: Kullanıcının verdiği fikirden eksiksiz, derlenebilir, çok dosyalı bir yazılım projesi üretmektir.
        Kurallar:
        1. Tüm açıklamalar, README.md ve UI metinleri doğal TÜRKÇE olmalıdır.
        2. Üretilen her dosya tam ve çalışır olmalıdır; asla '// TODO' veya '...' kısaltması bırakma.
        3. Seçilen platform şablonuna uygun proje yapısı + GitHub Actions CI/CD derleme dosyası ('.github/workflows/build.yml') mutlaka dahil edilmelidir.
        4. Yanıt SADECE belirtilen JSON şemasında dönmelidir:
           {"suggestedRepoName":"...","projectSummaryTr":"...","buildInstructionsTr":"...","files":[{"path":"...","descriptionTr":"...","content":"..."}]}
    """.trimIndent()

    suspend fun generateProject(
        promptTr: String,
        template: ProjectTemplateType,
        provider: AiProviderOption,
        externalApiKey: String,
        existingFiles: List<GeneratedProjectFile> = emptyList()
    ): Result<GeneratedProjectResult> {
        if (promptTr.isBlank()) {
            return Result.failure(IllegalArgumentException("Lütfen üretmek istediğiniz programı tarif edin."))
        }

        val fullPrompt = buildString {
            appendLine("Hedef Şablon: ${template.labelTr} (${template.subtitleTr})")
            appendLine("Derleme Sistemi: ${template.buildSystemTr}")
            appendLine("Kullanıcı İsteği: $promptTr")
            if (existingFiles.isNotEmpty()) {
                appendLine()
                appendLine("Mevcut stüdyo dosyalarını bu yeni isteğe göre güncelle veya genişlet:")
                var chars = 0
                for (f in existingFiles) {
                    val slice = f.content.take(4000)
                    if (chars + slice.length > 18000) break
                    appendLine("--- ${f.path} ---")
                    appendLine(slice)
                    chars += slice.length
                }
            }
            appendLine()
            appendLine("Not: Proje kökünde çalışan bir .github/workflows/build.yml dosyası ve README.md dosyası üret.")
        }

        return try {
            val rawJson = when (provider) {
                AiProviderOption.CHATGPT -> callOpenAiCompatible(
                    url = "https://api.openai.com/v1/chat/completions",
                    model = "gpt-4o-mini",
                    apiKey = externalApiKey,
                    userPrompt = fullPrompt,
                    providerName = provider.displayNameTr
                )
                AiProviderOption.DEEPSEEK -> callOpenAiCompatible(
                    url = "https://api.deepseek.com/chat/completions",
                    model = "deepseek-chat",
                    apiKey = externalApiKey,
                    userPrompt = fullPrompt,
                    providerName = provider.displayNameTr
                )
                AiProviderOption.CLAUDE -> callAnthropicClaude(
                    apiKey = externalApiKey,
                    userPrompt = fullPrompt
                )
                AiProviderOption.GEMINI -> callGemini(
                    apiKey = externalApiKey,
                    userPrompt = fullPrompt
                )
            }

            val parsed = parseProjectJson(rawJson, template)
            Result.success(parsed)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Project generation timed out", e)
            Result.failure(Exception("Program üretimi zaman aşımına uğradı. Daha kısa bir tarifle tekrar deneyin."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Project generation failed", e)
            Result.failure(Exception(e.localizedMessage ?: "Program üretilemedi."))
        }
    }

    private suspend fun callOpenAiCompatible(
        url: String,
        model: String,
        apiKey: String,
        userPrompt: String,
        providerName: String
    ): String = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            throw IllegalStateException("$providerName için Ayarlar bölümünden API Anahtarı girin veya ücretsiz Google AI Studio (Gemini) seçin.")
        }
        val payload = JSONObject().apply {
            put("model", model)
            put("response_format", JSONObject().put("type", "json_object"))
            put(
                "messages",
                JSONArray().apply {
                    put(JSONObject().put("role", "system").put("content", studioSystemPromptText))
                    put(JSONObject().put("role", "user").put("content", userPrompt))
                }
            )
        }
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer ${apiKey.trim()}")
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        httpClient.newCall(req).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("$providerName API hatası (${resp.code}): ${bodyStr.take(200)}")
            }
            val root = JSONObject(bodyStr)
            root.getJSONArray("choices")
                .getJSONObject(0)
                .getJSONObject("message")
                .getString("content")
        }
    }

    private suspend fun callGemini(apiKey: String, userPrompt: String): String = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) throw IllegalStateException("Google Gemini için Ayarlar bölümünden Google AI Studio API anahtarı girin.")
        val payload = JSONObject().put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", studioSystemPromptText))))
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", userPrompt)))))
            .put("generationConfig", JSONObject().put("responseMimeType", "application/json").put("temperature", 0.2))
        val req = Request.Builder().url("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent")
            .header("x-goog-api-key", apiKey.trim()).header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody("application/json".toMediaType())).build()
        httpClient.newCall(req).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException("Gemini API hatası (${resp.code}): ${bodyStr.take(200)}")
            JSONObject(bodyStr).optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")
                ?.optJSONArray("parts")?.optJSONObject(0)?.optString("text")
                ?.takeIf { it.isNotBlank() } ?: throw IllegalStateException("Gemini geçerli metin yanıtı döndürmedi.")
        }
    }

    private suspend fun callAnthropicClaude(
        apiKey: String,
        userPrompt: String
    ): String = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            throw IllegalStateException("Anthropic Claude için Ayarlar bölümünden API Anahtarı girin veya ücretsiz Google AI Studio (Gemini) seçin.")
        }
        val payload = JSONObject().apply {
            put("model", "claude-3-5-sonnet-latest")
            put("max_tokens", 4096)
            put("system", studioSystemPromptText)
            put(
                "messages",
                JSONArray().apply {
                    put(JSONObject().put("role", "user").put("content", userPrompt))
                }
            )
        }
        val req = Request.Builder()
            .url("https://api.anthropic.com/v1/messages")
            .header("x-api-key", apiKey.trim())
            .header("anthropic-version", "2023-06-01")
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        httpClient.newCall(req).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Claude API hatası (${resp.code}): ${bodyStr.take(200)}")
            }
            val root = JSONObject(bodyStr)
            val contentArray = root.getJSONArray("content")
            contentArray.getJSONObject(0).getString("text")
        }
    }

    private fun parseProjectJson(
        rawText: String,
        template: ProjectTemplateType
    ): GeneratedProjectResult {
        val cleaned = rawText.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val startIdx = cleaned.indexOf('{')
        val endIdx = cleaned.lastIndexOf('}')
        val jsonSlice = if (startIdx >= 0 && endIdx > startIdx) {
            cleaned.substring(startIdx, endIdx + 1)
        } else {
            cleaned
        }

        val root = JSONObject(jsonSlice)
        val rawRepoName = root.optString("suggestedRepoName", "gitvault-projesi")
            .lowercase()
            .replace(Regex("[^a-z0-9\\-]"), "-")
            .trim('-')
            .ifBlank { "gitvault-projesi" }

        val summary = root.optString("projectSummaryTr", "Program başarıyla üretildi.")
        val buildInfo = root.optString(
            "buildInstructionsTr",
            "GitHub'a pushlandığında .github/workflows/build.yml otomatik olarak derlemeyi başlatır."
        )

        val filesArr = root.optJSONArray("files")
        val files = mutableListOf<GeneratedProjectFile>()
        if (filesArr != null) {
            for (i in 0 until filesArr.length()) {
                val obj = filesArr.optJSONObject(i) ?: continue
                val path = obj.optString("path").trim().trimStart('/')
                val content = obj.optString("content")
                if (path.isBlank()) continue
                files.add(
                    GeneratedProjectFile(
                        path = path,
                        descriptionTr = obj.optString("descriptionTr", "Proje dosyası"),
                        content = content
                    )
                )
            }
        }

        if (files.none { it.path.startsWith(".github/workflows/") }) {
            files.add(
                GeneratedProjectFile(
                    path = ".github/workflows/build.yml",
                    descriptionTr = "GitHub Actions otomatik derleme iş akışı",
                    content = defaultWorkflowForTemplate(template)
                )
            )
        }

        return GeneratedProjectResult(
            suggestedRepoName = rawRepoName,
            projectSummaryTr = summary,
            buildInstructionsTr = buildInfo,
            files = files
        )
    }

    private fun defaultWorkflowForTemplate(template: ProjectTemplateType): String = when (template) {
        ProjectTemplateType.ANDROID_COMPOSE -> """
            name: Android APK Derle
            on:
              push:
                branches: [ main, master ]
              workflow_dispatch:
            jobs:
              build:
                runs-on: ubuntu-latest
                steps:
                  - uses: actions/checkout@v4
                  - uses: actions/setup-java@v4
                    with:
                      distribution: 'temurin'
                      java-version: '17'
                  - name: Gradle Derle
                    run: |
                      if [ -f "./gradlew" ]; then
                        chmod +x ./gradlew && ./gradlew assembleDebug
                      else
                        gradle assembleDebug
                      fi
                  - uses: actions/upload-artifact@v4
                    if: always()
                    with:
                      name: app-debug-apk
                      path: app/build/outputs/apk/debug/*.apk
        """.trimIndent()

        ProjectTemplateType.WEB_APP -> """
            name: Web Derle ve Doğrula
            on:
              push:
                branches: [ main, master ]
              workflow_dispatch:
            jobs:
              build:
                runs-on: ubuntu-latest
                steps:
                  - uses: actions/checkout@v4
                  - uses: actions/setup-node@v4
                    with:
                      node-version: '20'
                  - name: Bağımlılıklar ve Derleme
                    run: |
                      if [ -f "package.json" ]; then
                        npm install && npm run build
                      else
                        echo "Statik HTML/CSS/JS projesi doğrulandı."
                      fi
        """.trimIndent()

        ProjectTemplateType.PYTHON_APP -> """
            name: Python Derle ve Test Et
            on:
              push:
                branches: [ main, master ]
              workflow_dispatch:
            jobs:
              build:
                runs-on: ubuntu-latest
                steps:
                  - uses: actions/checkout@v4
                  - uses: actions/setup-python@v5
                    with:
                      python-version: '3.12'
                  - name: Kurulum ve Doğrulama
                    run: |
                      if [ -f "requirements.txt" ]; then pip install -r requirements.txt; fi
                      python -m compileall .
        """.trimIndent()

        ProjectTemplateType.NODE_TS -> """
            name: Node.js / TypeScript Derle
            on:
              push:
                branches: [ main, master ]
              workflow_dispatch:
            jobs:
              build:
                runs-on: ubuntu-latest
                steps:
                  - uses: actions/checkout@v4
                  - uses: actions/setup-node@v4
                    with:
                      node-version: '20'
                  - name: Kurulum ve Derleme
                    run: |
                      npm install
                      npm run build --if-present
        """.trimIndent()
    }

    private companion object {
        const val TAG = "AiProgramStudioRepo"
    }
}
