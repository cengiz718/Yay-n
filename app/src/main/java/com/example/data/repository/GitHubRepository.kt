package com.example.data.repository

import android.util.Base64
import com.aistudio.gitvault.BuildConfig
import com.example.data.model.CreatePullRequestBody
import com.example.data.model.CreateRefRequest
import com.example.data.model.CreateRepoRequest
import com.example.data.model.DeleteFileRequest
import com.example.data.model.GitHubBranch
import com.example.data.model.GitHubCommit
import com.example.data.model.GitHubContentItem
import com.example.data.model.GitHubPullRequest
import com.example.data.model.GitHubRepo
import com.example.data.model.GitHubUser
import com.example.data.model.GitHubWorkflowRun
import com.example.data.model.PutFileRequest
import com.example.data.model.PutFileResponse
import com.example.data.remote.GitHubApiService
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.io.IOException
import java.util.concurrent.TimeUnit

data class RepoSourceFile(
    val path: String,
    val sha: String,
    val content: String
)

class GitHubRepository(private val baseUrl: String = "https://api.github.com/") {

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val req = chain.request().newBuilder()
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", "GitVault-Android")
                .build()
            chain.proceed(req)
        }
        .addInterceptor(
            HttpLoggingInterceptor().apply {
                redactHeader("Authorization")
                level = if (BuildConfig.DEBUG) {
                    HttpLoggingInterceptor.Level.BASIC
                } else {
                    HttpLoggingInterceptor.Level.NONE
                }
            }
        )
        .build()

    private val api: GitHubApiService = Retrofit.Builder()
        .baseUrl(baseUrl)
        .client(okHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(GitHubApiService::class.java)

    private fun authHeader(token: String?): String? =
        token?.trim()?.takeIf { it.isNotEmpty() }?.let { "Bearer $it" }

    private fun requireAuthHeader(token: String?): String =
        authHeader(token)
            ?: throw IllegalStateException("Bu işlem için Ayarlar bölümünden GitHub Token (PAT) girmeniz gerekir.")

    suspend fun fetchUserProfile(username: String, token: String?): Result<GitHubUser> =
        safeApiCall {
            val header = authHeader(token)
            if (header != null && username.equals("me", ignoreCase = true)) {
                api.getAuthenticatedUser(header)
            } else {
                api.getUser(username.trim(), header)
            }
        }

    suspend fun fetchRepos(username: String, token: String?): Result<List<GitHubRepo>> =
        safeApiCall {
            val header = authHeader(token)
            if (header != null) {
                val authUser = runCatching { api.getAuthenticatedUser(header) }.getOrNull()
                if (authUser != null && authUser.login.equals(username.trim(), ignoreCase = true)) {
                    api.getAuthenticatedRepos(authHeader = header)
                } else {
                    api.getUserRepos(username = username.trim(), authHeader = header)
                }
            } else {
                api.getUserRepos(username = username.trim(), authHeader = null)
            }
        }

    suspend fun createRepository(
        name: String,
        description: String,
        isPrivate: Boolean,
        autoInit: Boolean,
        token: String
    ): Result<GitHubRepo> = safeApiCall {
        val header = requireAuthHeader(token)
        api.createRepo(
            request = CreateRepoRequest(
                name = name.trim(),
                description = description.trim(),
                repoPrivate = isPrivate,
                autoInit = autoInit
            ),
            authHeader = header
        )
    }

    suspend fun fetchBranches(owner: String, repo: String, token: String?): Result<List<GitHubBranch>> =
        safeApiCall {
            api.getBranches(owner, repo, authHeader = authHeader(token))
        }

    suspend fun createBranch(
        owner: String,
        repo: String,
        newBranchName: String,
        fromBranch: String,
        token: String
    ): Result<String> = safeApiCall {
        val header = requireAuthHeader(token)
        val sourceRef = api.getBranchRef(owner, repo, fromBranch, header)
        val cleanBranch = newBranchName.trim().removePrefix("refs/heads/")
        api.createRef(
            owner = owner,
            repo = repo,
            request = CreateRefRequest(
                ref = "refs/heads/$cleanBranch",
                sha = sourceRef.refObject.sha
            ),
            authHeader = header
        )
        cleanBranch
    }

    suspend fun fetchDirectoryContents(
        owner: String,
        repo: String,
        path: String,
        branch: String,
        token: String?
    ): Result<List<GitHubContentItem>> = safeApiCall {
        val cleanPath = path.trim('/')
        api.getDirectoryContents(owner, repo, cleanPath, branch, authHeader(token))
            .sortedWith(compareBy<GitHubContentItem> { it.type != "dir" }.thenBy { it.name.lowercase() })
    }

    suspend fun fetchFileText(
        owner: String,
        repo: String,
        path: String,
        branch: String,
        token: String?
    ): Result<RepoSourceFile> = safeApiCall {
        val cleanPath = path.trim('/')
        val item = api.getFileContent(owner, repo, cleanPath, branch, authHeader(token))
        val rawBase64 = item.content.orEmpty().replace("\n", "")
        val decoded = if (rawBase64.isNotEmpty()) {
            Base64.decode(rawBase64, Base64.DEFAULT).toString(Charsets.UTF_8)
        } else {
            ""
        }
        RepoSourceFile(path = item.path, sha = item.sha, content = decoded)
    }

    suspend fun putFileBytes(
        owner: String,
        repo: String,
        path: String,
        branch: String,
        bytes: ByteArray,
        commitMessage: String,
        knownSha: String? = null,
        token: String
    ): Result<PutFileResponse> = safeApiCall {
        val header = requireAuthHeader(token)
        val cleanPath = path.trim('/')
        val existingSha = knownSha ?: runCatching {
            api.getFileContent(owner, repo, cleanPath, branch, header).sha
        }.getOrNull()

        val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
        api.putFile(
            owner = owner,
            repo = repo,
            path = cleanPath,
            request = PutFileRequest(
                message = commitMessage.ifBlank { "GitVault: $cleanPath güncellendi" },
                content = encoded,
                branch = branch,
                sha = existingSha
            ),
            authHeader = header
        )
    }

    suspend fun deleteRepoFile(
        owner: String,
        repo: String,
        path: String,
        sha: String,
        branch: String,
        commitMessage: String,
        token: String
    ): Result<Unit> = safeApiCall {
        val header = requireAuthHeader(token)
        val cleanPath = path.trim('/')
        api.deleteFile(
            owner = owner,
            repo = repo,
            path = cleanPath,
            request = DeleteFileRequest(
                message = commitMessage.ifBlank { "GitVault: $cleanPath silindi" },
                sha = sha,
                branch = branch
            ),
            authHeader = header
        )
        Unit
    }

    suspend fun uploadBatchToRepo(
        owner: String,
        repo: String,
        branch: String,
        files: List<Pair<String, ByteArray>>,
        commitMessagePrefix: String,
        token: String,
        onProgress: (done: Int, total: Int, currentPath: String) -> Unit
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            requireAuthHeader(token)
            val validFiles = files.filter { (path, bytes) ->
                path.isNotBlank() && bytes.size <= 1_500_000
            }
            var uploadedCount = 0
            validFiles.forEachIndexed { index, (path, bytes) ->
                onProgress(index, validFiles.size, path)
                val res = putFileBytes(
                    owner = owner,
                    repo = repo,
                    path = path,
                    branch = branch,
                    bytes = bytes,
                    commitMessage = "$commitMessagePrefix: $path",
                    knownSha = null,
                    token = token
                )
                if (res.isFailure) {
                    return@withContext Result.failure(
                        res.exceptionOrNull() ?: IllegalStateException("$path yüklenemedi")
                    )
                }
                uploadedCount++
            }
            onProgress(validFiles.size, validFiles.size, "Tamamlandı")
            Result.success(uploadedCount)
        } catch (e: Exception) {
            Result.failure(Exception(formatErrorMessage(e)))
        }
    }

    suspend fun fetchCommits(
        owner: String,
        repo: String,
        branch: String,
        token: String?
    ): Result<List<GitHubCommit>> = safeApiCall {
        api.getCommits(owner, repo, branch, authHeader = authHeader(token))
    }

    suspend fun fetchPullRequests(
        owner: String,
        repo: String,
        token: String?
    ): Result<List<GitHubPullRequest>> = safeApiCall {
        api.getPullRequests(owner, repo, authHeader = authHeader(token))
    }

    suspend fun createPullRequest(
        owner: String,
        repo: String,
        title: String,
        body: String,
        headBranch: String,
        baseBranch: String,
        token: String
    ): Result<GitHubPullRequest> = safeApiCall {
        val header = requireAuthHeader(token)
        api.createPullRequest(
            owner = owner,
            repo = repo,
            request = CreatePullRequestBody(
                title = title.trim(),
                body = body.trim(),
                head = headBranch.trim(),
                base = baseBranch.trim()
            ),
            authHeader = header
        )
    }

    suspend fun downloadRepoZip(
        owner: String,
        repo: String,
        branch: String,
        token: String?
    ): Result<ByteArray> = withContext(Dispatchers.IO) {
        try {
            val body = api.downloadZipball(owner, repo, branch, authHeader(token))
            val bytes = body.use { it.bytes() }
            Result.success(bytes)
        } catch (e: Exception) {
            Result.failure(Exception(formatErrorMessage(e)))
        }
    }

    suspend fun fetchWorkflowRuns(
        owner: String,
        repo: String,
        token: String?
    ): Result<List<GitHubWorkflowRun>> = safeApiCall {
        api.getWorkflowRuns(owner, repo, authHeader = authHeader(token)).workflowRuns
    }

    suspend fun rerunWorkflow(
        owner: String,
        repo: String,
        runId: Long,
        token: String
    ): Result<Unit> = safeApiCall {
        val header = requireAuthHeader(token)
        api.rerunWorkflow(owner, repo, runId, header)
        Unit
    }

    suspend fun collectCodeFilesForScan(
        owner: String,
        repo: String,
        branch: String,
        startPath: String = "",
        maxFiles: Int = 10,
        token: String?
    ): Result<List<RepoSourceFile>> = withContext(Dispatchers.IO) {
        try {
            val header = authHeader(token)
            val collected = mutableListOf<RepoSourceFile>()
            val queue = ArrayDeque<String>()
            queue.add(startPath.trim('/'))

            val codeExtensions = setOf(
                ".kt", ".kts", ".java", ".py", ".js", ".ts", ".tsx", ".jsx",
                ".go", ".rs", ".cpp", ".c", ".h", ".cs", ".php", ".rb",
                ".swift", ".dart", ".xml", ".json", ".yml", ".yaml", ".sql", ".sh"
            )
            val ignoredDirs = setOf("node_modules", ".git", "build", "dist", ".gradle", ".idea")

            var requests = 0
            while (queue.isNotEmpty() && collected.size < maxFiles && requests < 25) {
                val dir = queue.removeFirst()
                requests++
                val items = runCatching {
                    api.getDirectoryContents(owner, repo, dir, branch, header)
                }.getOrElse { emptyList() }

                for (item in items) {
                    if (collected.size >= maxFiles) break
                    if (item.type == "dir") {
                        if (item.name !in ignoredDirs && !item.name.startsWith(".")) {
                            queue.addLast(item.path)
                        }
                    } else if (item.type == "file" && item.size in 1..45_000) {
                        val lower = item.name.lowercase()
                        if (codeExtensions.any { lower.endsWith(it) }) {
                            requests++
                            val fileRes = fetchFileText(owner, repo, item.path, branch, token)
                            fileRes.getOrNull()?.let { sourceFile ->
                                if (sourceFile.content.isNotBlank()) {
                                    collected.add(sourceFile)
                                }
                            }
                        }
                    }
                }
            }
            Result.success(collected)
        } catch (e: Exception) {
            Result.failure(Exception(formatErrorMessage(e)))
        }
    }

    private suspend fun <T> safeApiCall(block: suspend () -> T): Result<T> =
        withContext(Dispatchers.IO) {
            try {
                Result.success(block())
            } catch (e: Exception) {
                Result.failure(Exception(formatErrorMessage(e), e))
            }
        }

    private fun formatErrorMessage(e: Exception): String {
        return when (e) {
            is HttpException -> {
                val errBody = runCatching { e.response()?.errorBody()?.string() }.getOrNull().orEmpty()
                when (e.code()) {
                    401 -> "GitHub kimlik doğrulaması başarısız (401). Token bilginizi kontrol edin."
                    403 -> if ("rate limit" in errBody.lowercase()) {
                        "GitHub API istek limiti aşıldı. Ayarlardan GitHub Token ekleyin."
                    } else {
                        "Erişim reddedildi (403). Token yetkilerini (repo scope) kontrol edin."
                    }
                    404 -> "Hedef repo, dal veya dosya bulunamadı (404)."
                    422 -> "Geçersiz işlem veya hedef zaten mevcut (422)."
                    else -> "GitHub API hatası (${e.code()})."
                }
            }
            is IOException -> "Ağ bağlantı hatası: İnternet bağlantınızı kontrol edin."
            else -> e.localizedMessage ?: "Beklenmeyen bir GitHub hatası oluştu."
        }
    }
}
