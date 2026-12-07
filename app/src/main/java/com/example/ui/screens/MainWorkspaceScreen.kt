package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.core.TokenPreferences
import com.example.data.repository.AiProgramStudioRepository
import com.example.data.repository.AiRepoFixerRepository
import com.example.data.repository.CloudVaultRepository
import com.example.data.repository.GitHubRepository
import com.example.data.repository.ZipFileManager
import com.example.ui.AppEvent
import com.example.ui.GitVaultViewModel
import com.example.ui.components.GitHubSettingsDialog
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

private data class NavTabItem(
    val title: String,
    val icon: ImageVector,
    val testTag: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainWorkspaceScreen(
    currentUserId: String,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: GitVaultViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                GitVaultViewModel(
                    currentUserId = currentUserId,
                    tokenPreferences = TokenPreferences(app),
                    gitHubRepository = GitHubRepository(),
                    zipFileManager = ZipFileManager(app),
                    cloudVaultRepository = CloudVaultRepository(db),
                    aiRepoFixerRepository = AiRepoFixerRepository(),
                    aiProgramStudioRepository = AiProgramStudioRepository()
                )
            }
        }
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val cloudTransfersState by viewModel.cloudTransfersState.collectAsStateWithLifecycle()
    val aiHistoryState by viewModel.aiHistoryState.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.completePendingSave(uri)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is AppEvent.ShowMessage -> {
                    snackbarHostState.showSnackbar(event.message)
                }
                is AppEvent.SwitchTab -> {
                    selectedTab = event.tabIndex
                }
                is AppEvent.LaunchCreateDocument -> {
                    createDocumentLauncher.launch(event.suggestedName)
                }
                is AppEvent.ShareFileUri -> {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = event.mimeType
                        putExtra(Intent.EXTRA_STREAM, event.uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, event.title))
                }
            }
        }
    }

    val navItems = remember {
        listOf(
            NavTabItem("Depolar", Icons.Default.Hub, "nav_tab_repos"),
            NavTabItem("YZ Stüdyo", Icons.Default.AutoAwesome, "nav_tab_studio"),
            NavTabItem("ZIP & Dosya", Icons.Default.FolderZip, "nav_tab_zip"),
            NavTabItem("YZ Onarım", Icons.Default.AutoFixHigh, "nav_tab_ai"),
            NavTabItem("Bulut", Icons.Default.CloudDone, "nav_tab_cloud")
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 840.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("GitVault", style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = "github.com/${uiState.settings.username}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    actions = {
                        IconButton(
                            onClick = { showSettingsDialog = true },
                            modifier = Modifier.testTag("top_settings_button")
                        ) {
                            Icon(Icons.Default.Settings, contentDescription = "GitHub ayarları")
                        }
                        IconButton(
                            onClick = {
                                signOutUser(credentialManager, scope) {
                                    onSignedOut()
                                }
                            },
                            modifier = Modifier.testTag("top_signout_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Çıkış yap")
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        modifier = Modifier.navigationBarsPadding()
                    ) {
                        navItems.forEachIndexed { idx, item ->
                            NavigationBarItem(
                                selected = selectedTab == idx,
                                onClick = { selectedTab = idx },
                                icon = { Icon(item.icon, contentDescription = item.title) },
                                label = { Text(item.title) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        navItems.forEachIndexed { idx, item ->
                            NavigationRailItem(
                                selected = selectedTab == idx,
                                onClick = { selectedTab = idx },
                                icon = { Icon(item.icon, contentDescription = item.title) },
                                label = { Text(item.title) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (selectedTab) {
                        0 -> ReposTab(
                            uiState = uiState,
                            viewModel = viewModel,
                            onOpenSettings = { showSettingsDialog = true },
                            onTriggerAiScanForRepo = { repo ->
                                selectedTab = 3
                                viewModel.startAiScanForSelectedRepo(repo)
                            }
                        )
                        1 -> AiStudioTab(
                            uiState = uiState,
                            viewModel = viewModel,
                            onOpenSettings = { showSettingsDialog = true }
                        )
                        2 -> ZipFilesTab(
                            uiState = uiState,
                            viewModel = viewModel,
                            onTriggerAiScanForZip = {
                                selectedTab = 3
                                viewModel.startAiScanForZipWorkspace()
                            }
                        )
                        3 -> AiFixerTab(
                            uiState = uiState,
                            aiHistoryState = aiHistoryState,
                            viewModel = viewModel
                        )
                        4 -> CloudVaultTab(
                            uiState = uiState,
                            transfersState = cloudTransfersState,
                            viewModel = viewModel,
                            onShowToastMessage = { msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            }
                        )
                    }
                }
            }
        }
    }

    if (showSettingsDialog) {
        GitHubSettingsDialog(
            currentSettings = uiState.settings,
            onDismiss = { showSettingsDialog = false },
            onSave = { username, token, preferredProvider, openAiKey, deepSeekKey, claudeKey ->
                viewModel.saveGitHubSettings(
                    username = username,
                    token = token,
                    preferredProvider = preferredProvider,
                    openAiKey = openAiKey,
                    deepSeekKey = deepSeekKey,
                    claudeKey = claudeKey
                )
            }
        )
    }
}
