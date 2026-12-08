package com.example.ui

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AiProviderOption
import com.example.core.GitHubSettings
import com.example.core.TokenPreferences
import com.example.data.model.AiDetectedFix
import com.example.data.model.AiFixRecord
import com.example.data.model.LocalTransfer
import com.example.data.model.GeneratedProjectFile
import com.example.data.model.GeneratedProjectResult
import com.example.data.model.GitHubBranch
import com.example.data.model.GitHubCommit
import com.example.data.model.GitHubContentItem
import com.example.data.model.GitHubPullRequest
import com.example.data.model.GitHubRepo
import com.example.data.model.GitHubUser
import com.example.data.model.GitHubWorkflowRun
import com.example.data.model.ProjectTemplateType
import com.example.data.model.TransferType
import com.example.data.model.ZipEntryItem
import com.example.data.repository.AiProgramStudioRepository
import com.example.data.repository.AiRepoFixerRepository
import com.example.data.repository.LocalVaultRepository
import com.example.data.repository.GitHubRepository
import com.example.data.repository.RepoSourceFile
import com.example.data.repository.ZipFileManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface LocalVaultUiState<out T> {
    data object Loading : LocalVaultUiState<Nothing>
    data class Success<T>(val data: T) : LocalVaultUiState<T>
    data class Error(val message: String) : LocalVaultUiState<Nothing>
}

sealed interface PendingSaveAction {
    data class SaveBytes(val suggestedName: String, val mimeType: String, val bytes: ByteArray) : PendingSaveAction
}

sealed interface AppEvent {
    data class ShowMessage(val message: String, val isError: Boolean = false) : AppEvent
    data class ShareFileUri(val uri: Uri, val mimeType: String, val title: String) : AppEvent
    data class LaunchCreateDocument(val suggestedName: String, val mimeType: String) : AppEvent
    data class SwitchTab(val tabIndex: Int) : AppEvent
}

data class GitVaultUiState(
    val settings: GitHubSettings = GitHubSettings(),
    val userProfile: GitHubUser? = null,
    val repos: List<GitHubRepo> = emptyList(),
    val isLoadingRepos: Boolean = false,
    val repoError: String? = null,
    val repoSearchQuery: String = "",

    // Selected Repo Workspace
    val selectedRepo: GitHubRepo? = null,
    val branches: List<GitHubBranch> = emptyList(),
    val currentBranch: String = "main",
    val currentPath: String = "",
    val directoryItems: List<GitHubContentItem> = emptyList(),
    val commits: List<GitHubCommit> = emptyList(),
    val pullRequests: List<GitHubPullRequest> = emptyList(),
    val workflowRuns: List<GitHubWorkflowRun> = emptyList(),
    val isLoadingRepoDetail: Boolean = false,
    val openRepoDetailSubTab: Int = 0,

    // Active Repo File Viewer/Editor
    val editingRepoFile: RepoSourceFile? = null,
    val editingRepoFileSha: String? = null,
    val isSavingRepoFile: Boolean = false,

    // ZIP & File Workspace
    val workspaceName: String = "yeni-paket.zip",
    val zipEntries: List<ZipEntryItem> = emptyList(),
    val editingZipEntry: ZipEntryItem? = null,
    val isZipBusy: Boolean = false,
    val uploadProgressText: String? = null,

    // AI Program Studio (Google AI Studio / ChatGPT / DeepSeek / Claude)
    val studioPrompt: String = "",
    val studioTemplate: ProjectTemplateType = ProjectTemplateType.ANDROID_COMPOSE,
    val isStudioGenerating: Boolean = false,
    val studioResult: GeneratedProjectResult? = null,
    val studioError: String? = null,
    val editingStudioFile: GeneratedProjectFile? = null,

    // AI Repo Fixer
    val aiTargetMode: String = "REPO", // "REPO" or "ZIP"
    val aiGoalHint: String = "",
    val isAiScanning: Boolean = false,
    val aiOverallSummary: String? = null,
    val aiFixes: List<AiDetectedFix> = emptyList(),
    val aiError: String? = null,

    // Busy indicator for local/git mutations
    val isActionBusy: Boolean = false
)

class GitVaultViewModel(
    private val currentUserId: String,
    private val tokenPreferences: TokenPreferences,
    private val gitHubRepository: GitHubRepository,
    private val zipFileManager: ZipFileManager,
    private val localVaultRepository: LocalVaultRepository,
    private val aiRepoFixerRepository: AiRepoFixerRepository,
    private val aiProgramStudioRepository: AiProgramStudioRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(GitVaultUiState())
    val uiState: StateFlow<GitVaultUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<AppEvent>()
    val events: SharedFlow<AppEvent> = _events.asSharedFlow()

    private var pendingSave: PendingSaveAction? = null

    val localTransfersState: StateFlow<LocalVaultUiState<List<LocalTransfer>>> =
        localVaultRepository.observeTransfers(currentUserId)
            .map<List<LocalTransfer>, LocalVaultUiState<List<LocalTransfer>>> { LocalVaultUiState.Success(it) }
            .catch { error ->
                if (error is CancellationException) throw error
                val rootError = error
                Log.w(TAG, "Error observing local transfers", rootError)
                emit(LocalVaultUiState.Error(rootError.localizedMessage ?: "Yerel Kasa aktarımları yüklenemedi."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = LocalVaultUiState.Loading
            )

    val localAiHistoryState: StateFlow<LocalVaultUiState<List<AiFixRecord>>> =
        localVaultRepository.observeAiFixes(currentUserId)
            .map<List<AiFixRecord>, LocalVaultUiState<List<AiFixRecord>>> { LocalVaultUiState.Success(it) }
            .catch { error ->
                if (error is CancellationException) throw error
                val rootError = error
                Log.w(TAG, "Error observing AI fix history", rootError)
                emit(LocalVaultUiState.Error(rootError.localizedMessage ?: "YZ onarım geçmişi yüklenemedi."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = LocalVaultUiState.Loading
            )

    init {
        viewModelScope.launch {
            tokenPreferences.settingsFlow.collect { settings ->
                val previousUsername = _uiState.value.settings.username
                val previousToken = _uiState.value.settings.personalAccessToken
                _uiState.update { it.copy(settings = settings) }
                if (_uiState.value.repos.isEmpty() ||
                    previousUsername != settings.username ||
                    previousToken != settings.personalAccessToken
                ) {
                    refreshRepositories()
                }
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(repoSearchQuery = query) }
    }

    fun saveGitHubSettings(
        username: String,
        token: String,
        preferredProvider: AiProviderOption,
        openAiKey: String,
        deepSeekKey: String,
        claudeKey: String,
        geminiKey: String
    ) {
        viewModelScope.launch {
            tokenPreferences.saveSettings(
                username = username,
                token = token,
                preferredAiProvider = preferredProvider,
                openAiApiKey = openAiKey,
                deepSeekApiKey = deepSeekKey,
                claudeApiKey = claudeKey,
                geminiApiKey = geminiKey
            )
            emitMessage("GitHub ve YZ Stüdyo ayarları kaydedildi.")
        }
    }

    fun selectAiProvider(provider: AiProviderOption) {
        viewModelScope.launch {
            tokenPreferences.setPreferredProvider(provider)
        }
    }

    fun refreshRepositories() {
        val settings = _uiState.value.settings
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingRepos = true, repoError = null) }
            if (settings.username.isBlank()) {
                _uiState.update {
                    it.copy(
                        isLoadingRepos = false,
                        repoError = "GitHub kullanıcı adınızı Ayarlar bölümünden girin."
                    )
                }
                return@launch
            }
            val profileResult = gitHubRepository.fetchUserProfile(
                settings.username,
                settings.personalAccessToken
            )
            val reposResult = gitHubRepository.fetchRepos(
                settings.username,
                settings.personalAccessToken
            )
            _uiState.update { state ->
                state.copy(
                    isLoadingRepos = false,
                    userProfile = profileResult.getOrNull() ?: state.userProfile,
                    repos = reposResult.getOrDefault(state.repos),
                    repoError = reposResult.exceptionOrNull()?.localizedMessage
                )
            }
        }
    }

    fun createNewRepository(
        name: String,
        description: String,
        isPrivate: Boolean,
        autoInit: Boolean,
        alsoUploadWorkspace: Boolean
    ) {
        val token = _uiState.value.settings.personalAccessToken
        if (token.isBlank()) {
            viewModelScope.launch {
                emitMessage("Yeni repo oluşturmak için önce Ayarlar'dan GitHub Token (PAT) ekleyin.", true)
            }
            return
        }
        if (name.isBlank()) {
            viewModelScope.launch { emitMessage("Repo adı boş olamaz.", true) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isActionBusy = true) }
            val res = gitHubRepository.createRepository(
                name = name,
                description = description,
                isPrivate = isPrivate,
                autoInit = autoInit,
                token = token
            )
            res.onSuccess { createdRepo ->
                if (alsoUploadWorkspace && _uiState.value.zipEntries.isNotEmpty()) {
                    val owner = createdRepo.fullName.substringBefore('/')
                    val filesToUpload = zipFileManager
                        .stripGitHubRootFolderIfUniform(_uiState.value.zipEntries)
                        .filter { !it.isDirectory }
                        .map { it.path to it.bytes }
                    val uploadRes = gitHubRepository.uploadBatchToRepo(
                        owner = owner,
                        repo = createdRepo.name,
                        branch = createdRepo.defaultBranch.ifBlank { "main" },
                        files = filesToUpload,
                        commitMessagePrefix = "GitVault ilk yükleme",
                        token = token,
                        onProgress = { done, total, path ->
                            _uiState.update {
                                it.copy(uploadProgressText = "$done/$total yükleniyor: $path")
                            }
                        }
                    )
                    _uiState.update { it.copy(uploadProgressText = null) }
                    uploadRes.onSuccess { count ->
                        emitMessage("'${createdRepo.name}' oluşturuldu ve $count dosya yüklendi!")
                    }.onFailure { err ->
                        emitMessage("Repo oluşturuldu fakat dosyalar yüklenemedi: ${err.localizedMessage}", true)
                    }
                } else {
                    emitMessage("'${createdRepo.fullName}' deposu başarıyla oluşturuldu!")
                }
                refreshRepositories()
                selectRepository(createdRepo)
            }.onFailure { err ->
                emitMessage(err.localizedMessage ?: "Repo oluşturulamadı.", true)
            }
            _uiState.update { it.copy(isActionBusy = false) }
        }
    }

    fun selectRepository(repo: GitHubRepo, initialSubTab: Int = 0) {
        _uiState.update {
            it.copy(
                selectedRepo = repo,
                currentBranch = repo.defaultBranch.ifBlank { "main" },
                currentPath = "",
                directoryItems = emptyList(),
                branches = emptyList(),
                commits = emptyList(),
                pullRequests = emptyList(),
                workflowRuns = emptyList(),
                openRepoDetailSubTab = initialSubTab
            )
        }
        loadRepositoryWorkspace(repo, repo.defaultBranch.ifBlank { "main" }, "")
    }

    fun setRepoDetailSubTab(tab: Int) {
        _uiState.update { it.copy(openRepoDetailSubTab = tab) }
    }

    fun refreshWorkflowRuns() {
        val repo = _uiState.value.selectedRepo ?: return
        val owner = repo.fullName.substringBefore('/')
        val token = _uiState.value.settings.personalAccessToken
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingRepoDetail = true) }
            val runsRes = gitHubRepository.fetchWorkflowRuns(owner, repo.name, token)
            _uiState.update {
                it.copy(
                    isLoadingRepoDetail = false,
                    workflowRuns = runsRes.getOrDefault(it.workflowRuns)
                )
            }
            runsRes.onFailure { emitMessage(it.localizedMessage ?: "Derleme listesi alınamadı.", true) }
        }
    }

    fun rerunWorkflowRun(runId: Long) {
        val repo = _uiState.value.selectedRepo ?: return
        val owner = repo.fullName.substringBefore('/')
        val token = _uiState.value.settings.personalAccessToken
        viewModelScope.launch {
            _uiState.update { it.copy(isActionBusy = true) }
            gitHubRepository.rerunWorkflow(owner, repo.name, runId, token)
                .onSuccess {
                    emitMessage("GitHub Actions derlemesi yeniden tetiklendi.")
                    refreshWorkflowRuns()
                }
                .onFailure { emitMessage(it.localizedMessage ?: "Derleme başlatılamadı.", true) }
            _uiState.update { it.copy(isActionBusy = false) }
        }
    }

    fun closeSelectedRepository() {
        _uiState.update {
            it.copy(
                selectedRepo = null,
                editingRepoFile = null,
                editingRepoFileSha = null
            )
        }
    }

    fun switchBranch(branch: String) {
        val repo = _uiState.value.selectedRepo ?: return
        _uiState.update { it.copy(currentBranch = branch, currentPath = "") }
        loadRepositoryWorkspace(repo, branch, "")
    }

    fun navigateDirectory(path: String) {
        val repo = _uiState.value.selectedRepo ?: return
        _uiState.update { it.copy(currentPath = path) }
        loadRepositoryDirectoryOnly(repo, _uiState.value.currentBranch, path)
    }

    fun navigateUpDirectory() {
        val current = _uiState.value.currentPath
        if (current.isBlank()) return
        val parent = if ('/' in current) current.substringBeforeLast('/') else ""
        navigateDirectory(parent)
    }

    private fun loadRepositoryWorkspace(repo: GitHubRepo, branch: String, path: String) {
        val owner = repo.fullName.substringBefore('/')
        val token = _uiState.value.settings.personalAccessToken
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingRepoDetail = true) }
            val branchesRes = gitHubRepository.fetchBranches(owner, repo.name, token)
            val dirRes = gitHubRepository.fetchDirectoryContents(owner, repo.name, path, branch, token)
            val commitsRes = gitHubRepository.fetchCommits(owner, repo.name, branch, token)
            val prsRes = gitHubRepository.fetchPullRequests(owner, repo.name, token)
            val runsRes = gitHubRepository.fetchWorkflowRuns(owner, repo.name, token)
            _uiState.update {
                it.copy(
                    isLoadingRepoDetail = false,
                    branches = branchesRes.getOrDefault(emptyList()),
                    directoryItems = dirRes.getOrDefault(emptyList()),
                    commits = commitsRes.getOrDefault(emptyList()),
                    pullRequests = prsRes.getOrDefault(emptyList()),
                    workflowRuns = runsRes.getOrDefault(emptyList())
                )
            }
        }
    }

    private fun loadRepositoryDirectoryOnly(repo: GitHubRepo, branch: String, path: String) {
        val owner = repo.fullName.substringBefore('/')
        val token = _uiState.value.settings.personalAccessToken
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingRepoDetail = true) }
            val dirRes = gitHubRepository.fetchDirectoryContents(owner, repo.name, path, branch, token)
            _uiState.update {
                it.copy(
                    isLoadingRepoDetail = false,
                    directoryItems = dirRes.getOrDefault(emptyList())
                )
            }
            dirRes.onFailure { emitMessage(it.localizedMessage ?: "Klasör açılamadı.", true) }
        }
    }

    fun createBranch(newBranchName: String) {
        val repo = _uiState.value.selectedRepo ?: return
        val token = _uiState.value.settings.personalAccessToken
        if (newBranchName.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isActionBusy = true) }
            val owner = repo.fullName.substringBefore('/')
            val res = gitHubRepository.createBranch(
                owner = owner,
                repo = repo.name,
                newBranchName = newBranchName,
                fromBranch = _uiState.value.currentBranch,
                token = token
            )
            res.onSuccess { created ->
                emitMessage("'$created' dalı oluşturuldu.")
                switchBranch(created)
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Dal oluşturulamadı.", true)
            }
            _uiState.update { it.copy(isActionBusy = false) }
        }
    }

    fun createPullRequest(title: String, body: String, headBranch: String, baseBranch: String) {
        val repo = _uiState.value.selectedRepo ?: return
        val token = _uiState.value.settings.personalAccessToken
        viewModelScope.launch {
            _uiState.update { it.copy(isActionBusy = true) }
            val owner = repo.fullName.substringBefore('/')
            val res = gitHubRepository.createPullRequest(
                owner = owner,
                repo = repo.name,
                title = title,
                body = body,
                headBranch = headBranch,
                baseBranch = baseBranch,
                token = token
            )
            res.onSuccess { pr ->
                emitMessage("Pull Request #${pr.number} açıldı.")
                loadRepositoryWorkspace(repo, _uiState.value.currentBranch, _uiState.value.currentPath)
            }.onFailure {
                emitMessage(it.localizedMessage ?: "PR oluşturulamadı.", true)
            }
            _uiState.update { it.copy(isActionBusy = false) }
        }
    }

    fun openRepoFileForEditing(item: GitHubContentItem) {
        val repo = _uiState.value.selectedRepo ?: return
        val owner = repo.fullName.substringBefore('/')
        val token = _uiState.value.settings.personalAccessToken
        viewModelScope.launch {
            _uiState.update { it.copy(isActionBusy = true) }
            val res = gitHubRepository.fetchFileText(
                owner = owner,
                repo = repo.name,
                path = item.path,
                branch = _uiState.value.currentBranch,
                token = token
            )
            res.onSuccess { file ->
                _uiState.update { it.copy(editingRepoFile = file, editingRepoFileSha = file.sha) }
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Dosya içeriği okunamadı.", true)
            }
            _uiState.update { it.copy(isActionBusy = false) }
        }
    }

    fun dismissRepoFileEditor() {
        _uiState.update { it.copy(editingRepoFile = null, editingRepoFileSha = null) }
    }

    fun saveRepoFileChanges(path: String, newContent: String, commitMessage: String) {
        val repo = _uiState.value.selectedRepo ?: return
        val token = _uiState.value.settings.personalAccessToken
        val owner = repo.fullName.substringBefore('/')
        val cleanPath = path.trim().trimStart('/')
        if (cleanPath.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingRepoFile = true) }
            val res = gitHubRepository.putFileBytes(
                owner = owner,
                repo = repo.name,
                path = cleanPath,
                branch = _uiState.value.currentBranch,
                bytes = newContent.toByteArray(Charsets.UTF_8),
                commitMessage = commitMessage.ifBlank { "GitVault: $cleanPath güncellendi" },
                knownSha = _uiState.value.editingRepoFileSha,
                token = token
            )
            res.onSuccess {
                emitMessage("'$cleanPath' commit edilip gönderildi.")
                _uiState.update { it.copy(editingRepoFile = null, editingRepoFileSha = null) }
                loadRepositoryWorkspace(repo, _uiState.value.currentBranch, _uiState.value.currentPath)
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Dosya güncellenemedi.", true)
            }
            _uiState.update { it.copy(isSavingRepoFile = false) }
        }
    }

    fun uploadDeviceFileToCurrentRepo(uri: Uri) {
        val repo = _uiState.value.selectedRepo ?: return
        val token = _uiState.value.settings.personalAccessToken
        val owner = repo.fullName.substringBefore('/')
        viewModelScope.launch {
            _uiState.update { it.copy(isActionBusy = true) }
            val picked = zipFileManager.readSingleFileFromUri(uri)
            picked.onSuccess { file ->
                val targetPath = if (_uiState.value.currentPath.isBlank()) {
                    file.fileName
                } else {
                    "${_uiState.value.currentPath}/${file.fileName}"
                }
                val res = gitHubRepository.putFileBytes(
                    owner = owner,
                    repo = repo.name,
                    path = targetPath,
                    branch = _uiState.value.currentBranch,
                    bytes = file.bytes,
                    commitMessage = "GitVault: $targetPath yüklendi",
                    token = token
                )
                res.onSuccess {
                    emitMessage("'$targetPath' depoya yüklendi.")
                    loadRepositoryWorkspace(repo, _uiState.value.currentBranch, _uiState.value.currentPath)
                }.onFailure {
                    emitMessage(it.localizedMessage ?: "Yükleme başarısız.", true)
                }
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Cihazdan dosya okunamadı.", true)
            }
            _uiState.update { it.copy(isActionBusy = false) }
        }
    }

    fun deleteRepoFile(item: GitHubContentItem) {
        val repo = _uiState.value.selectedRepo ?: return
        val token = _uiState.value.settings.personalAccessToken
        val owner = repo.fullName.substringBefore('/')
        viewModelScope.launch {
            _uiState.update { it.copy(isActionBusy = true) }
            val res = gitHubRepository.deleteRepoFile(
                owner = owner,
                repo = repo.name,
                path = item.path,
                sha = item.sha,
                branch = _uiState.value.currentBranch,
                commitMessage = "GitVault: ${item.name} silindi",
                token = token
            )
            res.onSuccess {
                emitMessage("'${item.name}' silindi.")
                loadRepositoryWorkspace(repo, _uiState.value.currentBranch, _uiState.value.currentPath)
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Dosya silinemedi.", true)
            }
            _uiState.update { it.copy(isActionBusy = false) }
        }
    }

    fun downloadRepoFileToDevice(item: GitHubContentItem) {
        val repo = _uiState.value.selectedRepo ?: return
        val owner = repo.fullName.substringBefore('/')
        val token = _uiState.value.settings.personalAccessToken
        viewModelScope.launch {
            _uiState.update { it.copy(isActionBusy = true) }
            val res = gitHubRepository.fetchFileText(
                owner = owner,
                repo = repo.name,
                path = item.path,
                branch = _uiState.value.currentBranch,
                token = token
            )
            res.onSuccess { file ->
                val bytes = file.content.toByteArray(Charsets.UTF_8)
                requestDeviceSave(item.name, "application/octet-stream", bytes)
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Dosya indirilemedi.", true)
            }
            _uiState.update { it.copy(isActionBusy = false) }
        }
    }

    fun downloadRepoAsZip(openInWorkspace: Boolean, saveToLocal: Boolean, saveToDevice: Boolean) {
        val repo = _uiState.value.selectedRepo ?: return
        val owner = repo.fullName.substringBefore('/')
        val branch = _uiState.value.currentBranch
        val token = _uiState.value.settings.personalAccessToken
        viewModelScope.launch {
            _uiState.update { it.copy(isActionBusy = true) }
            val res = gitHubRepository.downloadRepoZip(owner, repo.name, branch, token)
            res.onSuccess { zipBytes ->
                val fileName = "${repo.name}-$branch.zip"
                if (openInWorkspace) {
                    val entries = zipFileManager.stripGitHubRootFolderIfUniform(
                        zipFileManager.parseZipBytes(zipBytes)
                    )
                    _uiState.update {
                        it.copy(
                            workspaceName = fileName,
                            zipEntries = entries
                        )
                    }
                    emitMessage("'$fileName' ZIP çalışma alanına açıldı (${entries.size} dosya).")
                    _events.emit(AppEvent.SwitchTab(2))
                }
                if (saveToLocal) {
                    val entriesCount = zipFileManager.parseZipBytes(zipBytes).size.coerceAtLeast(1)
                    val localVaultRes = localVaultRepository.uploadToLocalVault(
                        userId = currentUserId,
                        title = "${repo.name} ($branch)",
                        fileName = fileName,
                        transferType = TransferType.ZIP_ARCHIVE,
                        mimeType = "application/zip",
                        bytes = zipBytes,
                        entryCount = entriesCount,
                        sourceRepo = repo.fullName,
                        notes = "GitHub dalı: $branch"
                    )
                    localVaultRes.onSuccess { code ->
                        emitMessage("ZIP yerel kasa kasasına aktarıldı (Kod: $code).")
                    }.onFailure { err ->
                        emitMessage(err.localizedMessage ?: "Yerel kasaya yüklenemedi.", true)
                    }
                }
                if (saveToDevice) {
                    requestDeviceSave(fileName, "application/zip", zipBytes)
                }
            }.onFailure { err ->
                emitMessage(err.localizedMessage ?: "Repo ZIP olarak indirilemedi.", true)
            }
            _uiState.update { it.copy(isActionBusy = false) }
        }
    }

    // --- ZIP & File Workspace Operations ---

    fun openZipFromDevice(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isZipBusy = true) }
            val res = zipFileManager.readZipFromUri(uri)
            res.onSuccess { (name, entries) ->
                _uiState.update {
                    it.copy(
                        workspaceName = name,
                        zipEntries = entries
                    )
                }
                emitMessage("'$name' açıldı (${entries.size} dosya).")
            }.onFailure { err ->
                emitMessage(err.localizedMessage ?: "ZIP arşivi okunamadı.", true)
            }
            _uiState.update { it.copy(isZipBusy = false) }
        }
    }

    fun addOrUpdateFilesFromDevice(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isZipBusy = true) }
            val currentMap = _uiState.value.zipEntries.associateBy { it.path }.toMutableMap()
            var addedCount = 0
            for (uri in uris) {
                zipFileManager.readSingleFileFromUri(uri).onSuccess { picked ->
                    currentMap[picked.fileName] = ZipEntryItem(
                        path = picked.fileName,
                        bytes = picked.bytes,
                        isDirectory = false
                    )
                    addedCount++
                }
            }
            _uiState.update {
                it.copy(
                    zipEntries = currentMap.values.sortedBy { item -> item.path.lowercase() },
                    isZipBusy = false
                )
            }
            emitMessage("$addedCount dosya çalışma alanına eklendi/güncellendi.")
        }
    }

    fun openZipEntryEditor(entry: ZipEntryItem) {
        _uiState.update { it.copy(editingZipEntry = entry) }
    }

    fun dismissZipEntryEditor() {
        _uiState.update { it.copy(editingZipEntry = null) }
    }

    fun saveOrAddZipTextEntry(path: String, textContent: String) {
        val cleanPath = path.trim().trimStart('/')
        if (cleanPath.isBlank()) return
        val newEntry = ZipEntryItem(
            path = cleanPath,
            bytes = textContent.toByteArray(Charsets.UTF_8),
            isDirectory = false
        )
        _uiState.update { state ->
            val updated = state.zipEntries
                .filterNot { it.path == cleanPath }
                .plus(newEntry)
                .sortedBy { it.path.lowercase() }
            state.copy(zipEntries = updated, editingZipEntry = null)
        }
        viewModelScope.launch { emitMessage("'$cleanPath' güncellendi.") }
    }

    fun removeZipEntry(path: String) {
        _uiState.update { state ->
            state.copy(zipEntries = state.zipEntries.filterNot { it.path == path })
        }
    }

    fun exportWorkspaceZipToDevice() {
        val entries = _uiState.value.zipEntries
        if (entries.isEmpty()) {
            viewModelScope.launch { emitMessage("Dışa aktarılacak dosya yok.", true) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isZipBusy = true) }
            val bytes = zipFileManager.buildZipBytes(entries)
            val name = _uiState.value.workspaceName.let {
                if (it.lowercase().endsWith(".zip")) it else "$it.zip"
            }
            requestDeviceSave(name, "application/zip", bytes)
            _uiState.update { it.copy(isZipBusy = false) }
        }
    }

    fun exportSingleZipEntryToDevice(entry: ZipEntryItem) {
        val fileName = entry.path.substringAfterLast('/')
        requestDeviceSave(fileName, "application/octet-stream", entry.bytes)
    }

    fun shareWorkspaceZip() {
        val entries = _uiState.value.zipEntries
        if (entries.isEmpty()) {
            viewModelScope.launch { emitMessage("Paylaşılacak dosya yok.", true) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isZipBusy = true) }
            val bytes = zipFileManager.buildZipBytes(entries)
            val name = _uiState.value.workspaceName.let {
                if (it.lowercase().endsWith(".zip")) it else "$it.zip"
            }
            zipFileManager.exportToShareUri(name, bytes).onSuccess { uri ->
                _events.emit(AppEvent.ShareFileUri(uri, "application/zip", "$name Paylaş"))
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Paylaşım dosyası oluşturulamadı.", true)
            }
            _uiState.update { it.copy(isZipBusy = false) }
        }
    }

    fun uploadWorkspaceToGitHubRepo(targetRepo: GitHubRepo, branch: String, commitPrefix: String) {
        val token = _uiState.value.settings.personalAccessToken
        val entries = _uiState.value.zipEntries
        if (entries.isEmpty()) {
            viewModelScope.launch { emitMessage("Yüklenecek dosya bulunamadı.", true) }
            return
        }
        val cleanEntries = zipFileManager.stripGitHubRootFolderIfUniform(entries)
        val files = cleanEntries.filter { !it.isDirectory }.map { it.path to it.bytes }
        val owner = targetRepo.fullName.substringBefore('/')

        viewModelScope.launch {
            _uiState.update { it.copy(isZipBusy = true) }
            val res = gitHubRepository.uploadBatchToRepo(
                owner = owner,
                repo = targetRepo.name,
                branch = branch.ifBlank { targetRepo.defaultBranch },
                files = files,
                commitMessagePrefix = commitPrefix.ifBlank { "GitVault ZIP yüklemesi" },
                token = token,
                onProgress = { done, total, path ->
                    _uiState.update {
                        it.copy(uploadProgressText = "$done/$total dosya aktarılıyor: $path")
                    }
                }
            )
            _uiState.update { it.copy(isZipBusy = false, uploadProgressText = null) }
            res.onSuccess { count ->
                emitMessage("$count dosya '${targetRepo.fullName}' deposuna başarıyla pushlandı!")
            }.onFailure { err ->
                emitMessage(err.localizedMessage ?: "GitHub yüklemesi başarısız.", true)
            }
        }
    }

    fun saveWorkspaceToLocalVault(notes: String?) {
        val entries = _uiState.value.zipEntries
        if (entries.isEmpty()) {
            viewModelScope.launch { emitMessage("Yerel Kasaya gönderilecek dosya yok.", true) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isZipBusy = true) }
            val isSingleNonZip = entries.size == 1 && !_uiState.value.workspaceName.endsWith(".zip", true)
            val bytes = if (isSingleNonZip) entries.first().bytes else zipFileManager.buildZipBytes(entries)
            val fileName = if (isSingleNonZip) entries.first().path.substringAfterLast('/') else _uiState.value.workspaceName
            val type = if (isSingleNonZip) TransferType.SINGLE_FILE else TransferType.ZIP_ARCHIVE
            val mime = if (isSingleNonZip) "application/octet-stream" else "application/zip"

            val res = localVaultRepository.uploadToLocalVault(
                userId = currentUserId,
                title = fileName,
                fileName = fileName,
                transferType = type,
                mimeType = mime,
                bytes = bytes,
                entryCount = entries.size,
                sourceRepo = _uiState.value.selectedRepo?.fullName,
                notes = notes
            )
            res.onSuccess { code ->
                emitMessage("Yerel Kasaya kaydedildi! Aktarım Kodu: $code")
            }.onFailure { err ->
                emitMessage(err.localizedMessage ?: "Yerel Kasaa kaydedilemedi.", true)
            }
            _uiState.update { it.copy(isZipBusy = false) }
        }
    }

    // --- Local Vault Operations ---

    fun uploadDeviceFileToLocalVault(uri: Uri, notes: String?) {
        viewModelScope.launch {
            _uiState.update { it.copy(isActionBusy = true) }
            zipFileManager.readSingleFileFromUri(uri).onSuccess { picked ->
                val isZip = picked.fileName.lowercase().endsWith(".zip")
                val entryCount = if (isZip) {
                    runCatching { zipFileManager.parseZipBytes(picked.bytes).size }.getOrDefault(1).coerceAtLeast(1)
                } else 1
                val res = localVaultRepository.uploadToLocalVault(
                    userId = currentUserId,
                    title = picked.fileName,
                    fileName = picked.fileName,
                    transferType = if (isZip) TransferType.ZIP_ARCHIVE else TransferType.SINGLE_FILE,
                    mimeType = picked.mimeType,
                    bytes = picked.bytes,
                    entryCount = entryCount,
                    sourceRepo = _uiState.value.selectedRepo?.fullName,
                    notes = notes
                )
                res.onSuccess { code ->
                    emitMessage("'${picked.fileName}' yerel kasaya yüklendi (Kod: $code).")
                }.onFailure { err ->
                    emitMessage(err.localizedMessage ?: "Yerel kasaya kaydedilemedi.", true)
                }
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Dosya okunamadı.", true)
            }
            _uiState.update { it.copy(isActionBusy = false) }
        }
    }

    fun uploadQuickSnippetToLocal(title: String, fileName: String, contentText: String) {
        if (contentText.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isActionBusy = true) }
            val cleanName = fileName.trim().ifBlank { "not.txt" }
            val res = localVaultRepository.uploadToLocalVault(
                userId = currentUserId,
                title = title.trim().ifBlank { cleanName },
                fileName = cleanName,
                transferType = TransferType.CODE_SNIPPET,
                mimeType = "text/plain",
                bytes = contentText.toByteArray(Charsets.UTF_8),
                entryCount = 1,
                sourceRepo = _uiState.value.selectedRepo?.fullName,
                notes = "Hızlı yerel kasa kaydı"
            )
            res.onSuccess { code ->
                emitMessage("Yerel Kasaya eklendi (Kod: $code).")
            }.onFailure { err ->
                emitMessage(err.localizedMessage ?: "Yerel kasaya kaydedilemedi.", true)
            }
            _uiState.update { it.copy(isActionBusy = false) }
        }
    }

    fun downloadLocalTransferToDevice(transfer: LocalTransfer) {
        val bytes = localVaultRepository.decodeTransferBytes(transfer)
        requestDeviceSave(transfer.fileName, transfer.mimeType, bytes)
    }

    fun openLocalTransferInWorkspace(transfer: LocalTransfer) {
        viewModelScope.launch {
            val bytes = localVaultRepository.decodeTransferBytes(transfer)
            val entries = if (transfer.fileName.lowercase().endsWith(".zip")) {
                zipFileManager.parseZipBytes(bytes)
            } else {
                listOf(ZipEntryItem(path = transfer.fileName, bytes = bytes, isDirectory = false))
            }
            _uiState.update {
                it.copy(
                    workspaceName = transfer.fileName,
                    zipEntries = entries
                )
            }
            emitMessage("'${transfer.title}' çalışma alanına açıldı.")
            _events.emit(AppEvent.SwitchTab(2))
        }
    }

    fun pushLocalTransferToGitHub(transfer: LocalTransfer, targetRepo: GitHubRepo, branch: String) {
        val token = _uiState.value.settings.personalAccessToken
        viewModelScope.launch {
            _uiState.update { it.copy(isActionBusy = true) }
            val bytes = localVaultRepository.decodeTransferBytes(transfer)
            val filesToUpload: List<Pair<String, ByteArray>> =
                if (transfer.fileName.lowercase().endsWith(".zip")) {
                    zipFileManager.stripGitHubRootFolderIfUniform(
                        zipFileManager.parseZipBytes(bytes)
                    ).filter { !it.isDirectory }.map { it.path to it.bytes }
                } else {
                    listOf(transfer.fileName to bytes)
                }
            val owner = targetRepo.fullName.substringBefore('/')
            val res = gitHubRepository.uploadBatchToRepo(
                owner = owner,
                repo = targetRepo.name,
                branch = branch.ifBlank { targetRepo.defaultBranch },
                files = filesToUpload,
                commitMessagePrefix = "GitVault Yerel Kasa Aktarımı (${transfer.shareCode})",
                token = token,
                onProgress = { _, _, _ -> }
            )
            res.onSuccess { count ->
                emitMessage("$count dosya '${targetRepo.fullName}' deposuna pushlandı.")
            }.onFailure { err ->
                emitMessage(err.localizedMessage ?: "Push başarısız.", true)
            }
            _uiState.update { it.copy(isActionBusy = false) }
        }
    }

    fun deleteLocalTransfer(transferId: String) {
        viewModelScope.launch {
            val res = localVaultRepository.deleteTransfer(transferId)
            res.onSuccess { emitMessage("Yerel kasa öğesi silindi.") }
                .onFailure { emitMessage(it.localizedMessage ?: "Silinemedi.", true) }
        }
    }

    // --- AI Repo Auto-Fixer ---

    fun setAiTargetMode(mode: String) {
        _uiState.update { it.copy(aiTargetMode = mode) }
    }

    fun updateAiGoalHint(hint: String) {
        _uiState.update { it.copy(aiGoalHint = hint) }
    }

    fun startAiScanForSelectedRepo(repo: GitHubRepo? = _uiState.value.selectedRepo) {
        val target = repo ?: _uiState.value.repos.firstOrNull()
        if (target == null) {
            viewModelScope.launch { emitMessage("Önce taranacak bir GitHub deposu seçin.", true) }
            return
        }
        val branch = if (_uiState.value.selectedRepo?.id == target.id) {
            _uiState.value.currentBranch
        } else {
            target.defaultBranch.ifBlank { "main" }
        }
        val owner = target.fullName.substringBefore('/')
        val token = _uiState.value.settings.personalAccessToken

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    selectedRepo = target,
                    currentBranch = branch,
                    aiTargetMode = "REPO",
                    isAiScanning = true,
                    aiError = null,
                    aiOverallSummary = null,
                    aiFixes = emptyList()
                )
            }
            val filesRes = gitHubRepository.collectCodeFilesForScan(
                owner = owner,
                repo = target.name,
                branch = branch,
                token = token
            )
            val files = filesRes.getOrElse { err ->
                _uiState.update {
                    it.copy(
                        isAiScanning = false,
                        aiError = err.localizedMessage ?: "Depo dosyaları okunamadı."
                    )
                }
                return@launch
            }
            if (files.isEmpty()) {
                _uiState.update {
                    it.copy(
                        isAiScanning = false,
                        aiError = "Bu depoda taranabilecek uygun kod dosyası bulunamadı."
                    )
                }
                return@launch
            }
            val scanRes = aiRepoFixerRepository.analyzeAndGenerateFixes(
                targetName = "${target.fullName} ($branch)",
                files = files,
                userGoalTr = _uiState.value.aiGoalHint,
                apiKey = _uiState.value.settings.keyForProvider(_uiState.value.settings.preferredAiProvider),
                provider = _uiState.value.settings.preferredAiProvider
            )
            scanRes.onSuccess { result ->
                _uiState.update {
                    it.copy(
                        isAiScanning = false,
                        aiOverallSummary = result.overallSummaryTr,
                        aiFixes = result.fixes
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isAiScanning = false,
                        aiError = err.localizedMessage ?: "YZ analizi başarısız oldu."
                    )
                }
            }
        }
    }

    fun startAiScanForZipWorkspace() {
        val entries = _uiState.value.zipEntries.filter { it.isLikelyText && it.sizeBytes in 1..45_000 }
        if (entries.isEmpty()) {
            viewModelScope.launch {
                emitMessage("ZIP çalışma alanında taranacak metin/kod dosyası bulunamadı.", true)
            }
            return
        }
        val sourceFiles = entries.take(10).map { entry ->
            RepoSourceFile(path = entry.path, sha = "", content = entry.decodeText())
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    aiTargetMode = "ZIP",
                    isAiScanning = true,
                    aiError = null,
                    aiOverallSummary = null,
                    aiFixes = emptyList()
                )
            }
            val scanRes = aiRepoFixerRepository.analyzeAndGenerateFixes(
                targetName = _uiState.value.workspaceName,
                files = sourceFiles,
                userGoalTr = _uiState.value.aiGoalHint,
                apiKey = _uiState.value.settings.keyForProvider(_uiState.value.settings.preferredAiProvider),
                provider = _uiState.value.settings.preferredAiProvider
            )
            scanRes.onSuccess { result ->
                _uiState.update {
                    it.copy(
                        isAiScanning = false,
                        aiOverallSummary = result.overallSummaryTr,
                        aiFixes = result.fixes
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isAiScanning = false,
                        aiError = err.localizedMessage ?: "YZ analizi başarısız oldu."
                    )
                }
            }
        }
    }

    fun applySingleAiFix(fix: AiDetectedFix) {
        viewModelScope.launch {
            applyFixInternal(fix)
        }
    }

    fun applyAllAiFixes() {
        val pending = _uiState.value.aiFixes.filter { !it.applied }
        if (pending.isEmpty()) return
        viewModelScope.launch {
            var successCount = 0
            for (fix in pending) {
                if (applyFixInternal(fix)) {
                    successCount++
                }
            }
            if (successCount > 0) {
                emitMessage("$successCount onarım başarıyla uygulandı!")
            }
        }
    }

    private suspend fun applyFixInternal(fix: AiDetectedFix): Boolean {
        _uiState.update { state ->
            state.copy(aiFixes = state.aiFixes.map { if (it.id == fix.id) it.copy(applying = true) else it })
        }

        val mode = _uiState.value.aiTargetMode
        if (mode == "ZIP") {
            val newBytes = fix.fixedFullContent.toByteArray(Charsets.UTF_8)
            _uiState.update { state ->
                val updatedZip = state.zipEntries.filterNot { it.path == fix.filePath }
                    .plus(ZipEntryItem(path = fix.filePath, bytes = newBytes, isDirectory = false))
                    .sortedBy { it.path.lowercase() }
                state.copy(
                    zipEntries = updatedZip,
                    aiFixes = state.aiFixes.map {
                        if (it.id == fix.id) it.copy(applying = false, applied = true) else it
                    }
                )
            }
            localVaultRepository.recordAiFix(
                userId = currentUserId,
                repoFullName = _uiState.value.workspaceName,
                branch = "zip-workspace",
                filePath = fix.filePath,
                issueSummary = fix.issueTitle,
                fixSummary = fix.explanationTr,
                severity = fix.severity,
                appliedToGitHub = false,
                commitSha = null
            )
            emitMessage("'${fix.filePath}' ZIP çalışma alanında otomatik düzeltildi.")
            return true
        }

        val repo = _uiState.value.selectedRepo
        val token = _uiState.value.settings.personalAccessToken
        if (repo == null || token.isBlank()) {
            _uiState.update { state ->
                state.copy(aiFixes = state.aiFixes.map { if (it.id == fix.id) it.copy(applying = false) else it })
            }
            emitMessage("GitHub'a otomatik push için Ayarlar'dan GitHub Token (PAT) girin.", true)
            return false
        }

        val owner = repo.fullName.substringBefore('/')
        val branch = _uiState.value.currentBranch
        val putRes = gitHubRepository.putFileBytes(
            owner = owner,
            repo = repo.name,
            path = fix.filePath,
            branch = branch,
            bytes = fix.fixedFullContent.toByteArray(Charsets.UTF_8),
            commitMessage = fix.commitMessage,
            knownSha = null,
            token = token
        )
        return putRes.fold(
            onSuccess = { response ->
                val sha = response.commit?.sha
                _uiState.update { state ->
                    state.copy(
                        aiFixes = state.aiFixes.map {
                            if (it.id == fix.id) it.copy(applying = false, applied = true) else it
                        }
                    )
                }
                localVaultRepository.recordAiFix(
                    userId = currentUserId,
                    repoFullName = repo.fullName,
                    branch = branch,
                    filePath = fix.filePath,
                    issueSummary = fix.issueTitle,
                    fixSummary = fix.explanationTr,
                    severity = fix.severity,
                    appliedToGitHub = true,
                    commitSha = sha
                )
                emitMessage("'${fix.filePath}' düzeltildi ve $branch dalına pushlandı!")
                true
            },
            onFailure = { err ->
                _uiState.update { state ->
                    state.copy(aiFixes = state.aiFixes.map { if (it.id == fix.id) it.copy(applying = false) else it })
                }
                emitMessage(err.localizedMessage ?: "Düzeltme GitHub'a gönderilemedi.", true)
                false
            }
        )
    }

    // --- AI Program Studio Operations ---

    fun updateStudioPrompt(prompt: String) {
        _uiState.update { it.copy(studioPrompt = prompt) }
    }

    fun selectStudioTemplate(template: ProjectTemplateType) {
        _uiState.update { it.copy(studioTemplate = template) }
    }

    fun generateStudioProject(refineExisting: Boolean = false) {
        val state = _uiState.value
        val provider = state.settings.preferredAiProvider
        val externalKey = state.settings.keyForProvider(provider)
        val existingFiles = if (refineExisting) state.studioResult?.files.orEmpty() else emptyList()

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isStudioGenerating = true,
                    studioError = null
                )
            }
            val res = aiProgramStudioRepository.generateProject(
                promptTr = state.studioPrompt,
                template = state.studioTemplate,
                provider = provider,
                externalApiKey = externalKey,
                existingFiles = existingFiles
            )
            res.onSuccess { generated ->
                _uiState.update {
                    it.copy(
                        isStudioGenerating = false,
                        studioResult = generated
                    )
                }
                emitMessage("${generated.files.size} dosyalık proje üretildi! GitHub'a pushlayıp derleyebilirsiniz.")
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isStudioGenerating = false,
                        studioError = err.localizedMessage ?: "Program üretilemedi."
                    )
                }
            }
        }
    }

    fun openStudioFileEditor(file: GeneratedProjectFile) {
        _uiState.update { it.copy(editingStudioFile = file) }
    }

    fun dismissStudioFileEditor() {
        _uiState.update { it.copy(editingStudioFile = null) }
    }

    fun saveStudioFileEdit(path: String, newContent: String) {
        val cleanPath = path.trim().trimStart('/')
        if (cleanPath.isBlank()) return
        _uiState.update { state ->
            val current = state.studioResult ?: return@update state
            val updatedFiles = current.files
                .filterNot { it.path == cleanPath }
                .plus(
                    GeneratedProjectFile(
                        path = cleanPath,
                        descriptionTr = "Stüdyoda düzenlendi",
                        content = newContent
                    )
                )
            state.copy(
                studioResult = current.copy(files = updatedFiles),
                editingStudioFile = null
            )
        }
    }

    fun sendStudioProjectToZipWorkspace() {
        val result = _uiState.value.studioResult ?: return
        val zipEntries = result.files.map { file ->
            ZipEntryItem(
                path = file.path,
                bytes = file.content.toByteArray(Charsets.UTF_8),
                isDirectory = false
            )
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    workspaceName = "${result.suggestedRepoName}.zip",
                    zipEntries = zipEntries
                )
            }
            emitMessage("'${result.suggestedRepoName}.zip' çalışma alanına aktarıldı (${zipEntries.size} dosya).")
            _events.emit(AppEvent.SwitchTab(2))
        }
    }

    fun createRepoAndCompileStudioProject(repoName: String, isPrivate: Boolean) {
        val result = _uiState.value.studioResult ?: return
        val token = _uiState.value.settings.personalAccessToken
        if (token.isBlank()) {
            viewModelScope.launch {
                emitMessage("GitHub'da derlemek için Ayarlar'dan GitHub Token (PAT) ekleyin.", true)
            }
            return
        }
        val cleanRepoName = repoName.trim().ifBlank { result.suggestedRepoName }
        viewModelScope.launch {
            _uiState.update { it.copy(isActionBusy = true) }
            val createRes = gitHubRepository.createRepository(
                name = cleanRepoName,
                description = result.projectSummaryTr.take(200),
                isPrivate = isPrivate,
                autoInit = true,
                token = token
            )
            createRes.onSuccess { createdRepo ->
                val owner = createdRepo.fullName.substringBefore('/')
                val branch = createdRepo.defaultBranch.ifBlank { "main" }
                val filesToPush = result.files.map { it.path to it.content.toByteArray(Charsets.UTF_8) }
                val pushRes = gitHubRepository.uploadBatchToRepo(
                    owner = owner,
                    repo = createdRepo.name,
                    branch = branch,
                    files = filesToPush,
                    commitMessagePrefix = "GitVault YZ Stüdyo üretimi",
                    token = token,
                    onProgress = { done, total, path ->
                        _uiState.update {
                            it.copy(uploadProgressText = "$done/$total yükleniyor: $path")
                        }
                    }
                )
                _uiState.update { it.copy(uploadProgressText = null) }
                pushRes.onSuccess { count ->
                    emitMessage("$count dosya '${createdRepo.fullName}' deposuna pushlandı! GitHub Actions derlemesi başlatıldı.")
                    refreshRepositories()
                    selectRepository(createdRepo, initialSubTab = 3)
                    _events.emit(AppEvent.SwitchTab(0))
                }.onFailure { err ->
                    emitMessage("Repo oluşturuldu fakat dosyalar gönderilemedi: ${err.localizedMessage}", true)
                }
            }.onFailure { err ->
                emitMessage(err.localizedMessage ?: "Repo oluşturulamadı.", true)
            }
            _uiState.update { it.copy(isActionBusy = false) }
        }
    }

    fun pushStudioProjectToExistingRepo(targetRepo: GitHubRepo, branch: String) {
        val result = _uiState.value.studioResult ?: return
        val token = _uiState.value.settings.personalAccessToken
        val owner = targetRepo.fullName.substringBefore('/')
        val filesToPush = result.files.map { it.path to it.content.toByteArray(Charsets.UTF_8) }

        viewModelScope.launch {
            _uiState.update { it.copy(isActionBusy = true) }
            val pushRes = gitHubRepository.uploadBatchToRepo(
                owner = owner,
                repo = targetRepo.name,
                branch = branch.ifBlank { targetRepo.defaultBranch },
                files = filesToPush,
                commitMessagePrefix = "GitVault YZ Stüdyo derlemesi",
                token = token,
                onProgress = { done, total, path ->
                    _uiState.update {
                        it.copy(uploadProgressText = "$done/$total yükleniyor: $path")
                    }
                }
            )
            _uiState.update { it.copy(uploadProgressText = null, isActionBusy = false) }
            pushRes.onSuccess { count ->
                emitMessage("$count dosya '${targetRepo.fullName}' deposuna pushlandı! Actions sekmesinden derlemeyi izleyin.")
                selectRepository(targetRepo, initialSubTab = 3)
                _events.emit(AppEvent.SwitchTab(0))
            }.onFailure { err ->
                emitMessage(err.localizedMessage ?: "Push başarısız.", true)
            }
        }
    }

    // --- SAF CreateDocument Completion ---

    fun completePendingSave(destinationUri: Uri) {
        val action = pendingSave ?: return
        pendingSave = null
        if (action is PendingSaveAction.SaveBytes) {
            viewModelScope.launch {
                zipFileManager.writeBytesToUri(destinationUri, action.bytes)
                    .onSuccess { emitMessage("'${action.suggestedName}' cihaza kaydedildi.") }
                    .onFailure { emitMessage(it.localizedMessage ?: "Dosya kaydedilemedi.", true) }
            }
        }
    }

    private fun requestDeviceSave(suggestedName: String, mimeType: String, bytes: ByteArray) {
        pendingSave = PendingSaveAction.SaveBytes(suggestedName, mimeType, bytes)
        viewModelScope.launch {
            _events.emit(AppEvent.LaunchCreateDocument(suggestedName, mimeType))
        }
    }

    private suspend fun emitMessage(message: String, isError: Boolean = false) {
        _events.emit(AppEvent.ShowMessage(message, isError))
    }

    private companion object {
        const val TAG = "GitVaultVM"
    }
}
