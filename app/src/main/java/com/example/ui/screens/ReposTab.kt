package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.CallMerge
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.GitHubContentItem
import com.example.data.model.GitHubRepo
import com.example.data.model.GitHubWorkflowRun
import com.example.ui.GitVaultUiState
import com.example.ui.GitVaultViewModel
import com.example.ui.components.CodeEditorDialog
import com.example.ui.components.CreateRepoDialog
import com.example.ui.components.StatusPill
import com.example.ui.components.formatBytesTr
import com.example.ui.theme.MonoFontFamily

@Composable
fun ReposTab(
    uiState: GitVaultUiState,
    viewModel: GitVaultViewModel,
    onOpenSettings: () -> Unit,
    onTriggerAiScanForRepo: (GitHubRepo) -> Unit
) {
    val selectedRepo = uiState.selectedRepo
    var showCreateRepoDialog by remember { mutableStateOf(false) }

    if (selectedRepo != null) {
        BackHandler {
            viewModel.closeSelectedRepository()
        }
        RepoDetailWorkspace(
            repo = selectedRepo,
            uiState = uiState,
            viewModel = viewModel,
            onBack = { viewModel.closeSelectedRepository() },
            onTriggerAiScan = { onTriggerAiScanForRepo(selectedRepo) }
        )
    } else {
        RepoListScreen(
            uiState = uiState,
            onSearchChange = viewModel::updateSearchQuery,
            onRefresh = viewModel::refreshRepositories,
            onOpenSettings = onOpenSettings,
            onNewRepoClick = { showCreateRepoDialog = true },
            onSelectRepo = viewModel::selectRepository,
            onAiScanRepo = onTriggerAiScanForRepo
        )
    }

    if (showCreateRepoDialog) {
        CreateRepoDialog(
            hasWorkspaceFiles = uiState.zipEntries.isNotEmpty(),
            workspaceFileCount = uiState.zipEntries.size,
            onDismiss = { showCreateRepoDialog = false },
            onCreate = { name, desc, isPriv, autoInit, uploadWorkspace ->
                viewModel.createNewRepository(name, desc, isPriv, autoInit, uploadWorkspace)
            }
        )
    }
}

@Composable
private fun RepoListScreen(
    uiState: GitVaultUiState,
    onSearchChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onNewRepoClick: () -> Unit,
    onSelectRepo: (GitHubRepo) -> Unit,
    onAiScanRepo: (GitHubRepo) -> Unit
) {
    val filteredRepos = remember(uiState.repos, uiState.repoSearchQuery) {
        val q = uiState.repoSearchQuery.trim().lowercase()
        if (q.isEmpty()) uiState.repos
        else uiState.repos.filter {
            it.name.lowercase().contains(q) ||
                it.description.orEmpty().lowercase().contains(q) ||
                it.language.orEmpty().lowercase().contains(q)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (uiState.userProfile?.avatarUrl != null) {
                            AsyncImage(
                                model = uiState.userProfile.avatarUrl,
                                contentDescription = "GitHub profil fotoğrafı",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                            )
                        } else {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = CircleShape,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = uiState.settings.username.take(2).uppercase(),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = uiState.userProfile?.name ?: uiState.settings.username,
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "github.com/${uiState.settings.username} • ${uiState.repos.size} depo",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onRefresh,
                            modifier = Modifier.testTag("refresh_repos_button")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Depoları yenile")
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = onNewRepoClick,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("create_new_repo_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Yeni Repo Yükle")
                        }
                        OutlinedButton(
                            onClick = onOpenSettings,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.testTag("open_token_settings_button")
                        ) {
                            Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (uiState.settings.hasToken) "PAT Bağlı" else "Token Ekle")
                        }
                    }

                    if (!uiState.settings.hasToken) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Salt okunur mod: Yeni repo oluşturmak, commit atmak veya YZ düzeltmelerini pushlamak için 'Token Ekle' butonundan PAT girin.",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
        }

        if (uiState.uploadProgressText != null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(uiState.uploadProgressText, style = MaterialTheme.typography.labelLarge)
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = uiState.repoSearchQuery,
                onValueChange = onSearchChange,
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                placeholder = { Text("Depo, dil veya açıklama ara...") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("repo_search_input")
            )
        }

        if (uiState.isLoadingRepos) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
        } else if (uiState.repoError != null && uiState.repos.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = uiState.repoError,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Button(onClick = onRefresh) {
                            Text("Tekrar Dene")
                        }
                    }
                }
            }
        } else if (filteredRepos.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Depo bulunamadı", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Arama filtresini temizleyin veya yeni bir depo oluşturun.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filteredRepos, key = { it.id }) { repo ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectRepo(repo) }
                        .testTag("repo_card_${repo.name}")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = if (repo.repoPrivate) Icons.Default.Lock else Icons.Default.Public,
                                    contentDescription = if (repo.repoPrivate) "Özel depo" else "Açık depo",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = repo.name,
                                    style = MaterialTheme.typography.titleLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            StatusPill(
                                text = repo.defaultBranch,
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }

                        if (!repo.description.isNullOrBlank()) {
                            Text(
                                text = repo.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (!repo.language.isNullOrBlank()) {
                                StatusPill(
                                    text = repo.language,
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Star,
                                    contentDescription = "Yıldız",
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("${repo.stargazersCount}", style = MaterialTheme.typography.labelMedium)
                            }
                            Spacer(Modifier.weight(1f))
                            FilledTonalButton(
                                onClick = { onAiScanRepo(repo) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    Icons.Default.AutoFixHigh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("YZ Düzelt")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RepoDetailWorkspace(
    repo: GitHubRepo,
    uiState: GitVaultUiState,
    viewModel: GitVaultViewModel,
    onBack: () -> Unit,
    onTriggerAiScan: () -> Unit
) {
    val detailTab = uiState.openRepoDetailSubTab.coerceIn(0, 3)
    val uriHandler = LocalUriHandler.current
    var showNewFileDialog by remember { mutableStateOf(false) }
    var showNewBranchDialog by remember { mutableStateOf(false) }
    var showNewPrDialog by remember { mutableStateOf(false) }
    var showZipDownloadMenu by remember { mutableStateOf(false) }

    val pickFileForRepo = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.uploadDeviceFileToCurrentRepo(uri)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Header Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("repo_detail_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Depolara dön")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = repo.fullName,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Aktif Dal: ${uiState.currentBranch}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    FilledTonalButton(
                        onClick = onTriggerAiScan,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("repo_ai_autofix_button")
                    ) {
                        Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("YZ Onar")
                    }
                    Spacer(Modifier.width(6.dp))
                    IconButton(
                        onClick = { showZipDownloadMenu = true },
                        modifier = Modifier.testTag("repo_zip_download_button")
                    ) {
                        Icon(Icons.Default.FolderZip, contentDescription = "Repoyu ZIP olarak indir")
                    }
                }

                // Quick branch chips
                if (uiState.branches.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(top = 6.dp)
                    ) {
                        uiState.branches.forEach { branch ->
                            FilterChip(
                                selected = branch.name == uiState.currentBranch,
                                onClick = { viewModel.switchBranch(branch.name) },
                                label = { Text(branch.name) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.AccountTree,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            )
                        }
                        AssistChip(
                            onClick = { showNewBranchDialog = true },
                            label = { Text("+ Yeni Dal") }
                        )
                    }
                }
            }
        }

        if (uiState.isActionBusy || uiState.isLoadingRepoDetail) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        TabRow(selectedTabIndex = detailTab) {
            Tab(
                selected = detailTab == 0,
                onClick = { viewModel.setRepoDetailSubTab(0) },
                text = { Text("Dosyalar", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.testTag("repo_subtab_files")
            )
            Tab(
                selected = detailTab == 1,
                onClick = { viewModel.setRepoDetailSubTab(1) },
                text = { Text("Commitler", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.testTag("repo_subtab_commits")
            )
            Tab(
                selected = detailTab == 2,
                onClick = { viewModel.setRepoDetailSubTab(2) },
                text = { Text("Dallar & PR", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.testTag("repo_subtab_branches")
            )
            Tab(
                selected = detailTab == 3,
                onClick = {
                    viewModel.setRepoDetailSubTab(3)
                    viewModel.refreshWorkflowRuns()
                },
                text = { Text("Derleme", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.testTag("repo_subtab_actions")
            )
        }

        when (detailTab) {
            0 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                        ) {
                            if (uiState.currentPath.isNotBlank()) {
                                OutlinedButton(onClick = { viewModel.navigateUpDirectory() }) {
                                    Icon(Icons.Default.ArrowUpward, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Üst Klasör")
                                }
                            }
                            Button(
                                onClick = { showNewFileDialog = true },
                                modifier = Modifier.testTag("repo_new_file_button")
                            ) {
                                Icon(Icons.Default.NoteAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Yeni Dosya")
                            }
                            FilledTonalButton(
                                onClick = { pickFileForRepo.launch(arrayOf("*/*")) },
                                modifier = Modifier.testTag("repo_upload_device_file_button")
                            ) {
                                Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Cihazdan Yükle")
                            }
                        }
                    }

                    if (uiState.currentPath.isNotBlank()) {
                        item {
                            Text(
                                text = "/${uiState.currentPath}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    if (uiState.directoryItems.isEmpty() && !uiState.isLoadingRepoDetail) {
                        item {
                            Text(
                                text = "Bu dizin boş görünüyor.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 16.dp)
                            )
                        }
                    }

                    items(uiState.directoryItems, key = { it.path + it.type }) { item ->
                        RepoContentRow(
                            item = item,
                            onOpen = {
                                if (item.type == "dir") {
                                    viewModel.navigateDirectory(item.path)
                                } else {
                                    viewModel.openRepoFileForEditing(item)
                                }
                            },
                            onDownload = { viewModel.downloadRepoFileToDevice(item) },
                            onDelete = { viewModel.deleteRepoFile(item) }
                        )
                    }
                }
            }

            1 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (uiState.commits.isEmpty()) {
                        item {
                            Text(
                                text = "Henüz commit kaydı bulunamadı.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    items(uiState.commits, key = { it.sha }) { commit ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    Icons.Default.History,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = commit.commit.message.lines().firstOrNull().orEmpty(),
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = "${commit.commit.author?.name ?: "Bilinmiyor"} • ${commit.sha.take(7)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = { showNewBranchDialog = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.AccountTree, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Yeni Dal Aç")
                            }
                            FilledTonalButton(
                                onClick = { showNewPrDialog = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.CallMerge, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("PR Oluştur")
                            }
                        }
                    }

                    item {
                        Text(
                            text = "Açık Pull Requestler (${uiState.pullRequests.size})",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }

                    if (uiState.pullRequests.isEmpty()) {
                        item {
                            Text(
                                text = "Açık Pull Request bulunmuyor.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        items(uiState.pullRequests, key = { it.number }) { pr ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "#${pr.number} ${pr.title}",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = "${pr.head.ref} -> ${pr.base.ref}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            3 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "GitHub Actions Derlemeleri",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "Push sonrası çalışan derleme ve CI akışları",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            FilledTonalButton(
                                onClick = { viewModel.refreshWorkflowRuns() },
                                modifier = Modifier.testTag("repo_actions_refresh_button")
                            ) {
                                Icon(
                                    Icons.Default.Refresh,
                                    contentDescription = "Durumu Yenile",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Durumu Yenile")
                            }
                        }
                    }

                    if (uiState.workflowRuns.isEmpty()) {
                        item {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Default.Build,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "Henüz derleme çalıştırması yok",
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                    }
                                    Text(
                                        text = "YZ Stüdyo'dan yeni bir proje pushladığınızda .github/workflows/build.yml dosyası otomatik tetiklenir.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        items(uiState.workflowRuns, key = { it.id }) { run ->
                            WorkflowRunCard(
                                run = run,
                                onRerun = { viewModel.rerunWorkflowRun(run.id) },
                                onOpenBrowser = {
                                    if (run.htmlUrl.isNotBlank()) {
                                        runCatching { uriHandler.openUri(run.htmlUrl) }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    // Repo File Editor
    val editingFile = uiState.editingRepoFile
    if (editingFile != null) {
        CodeEditorDialog(
            title = "Dosya Düzenle & Commit Et",
            initialPath = editingFile.path,
            initialContent = editingFile.content,
            allowPathEdit = false,
            showCommitMessage = true,
            isSaving = uiState.isSavingRepoFile,
            onDismiss = { viewModel.dismissRepoFileEditor() },
            onSave = { path, content, msg ->
                viewModel.saveRepoFileChanges(path, content, msg)
            }
        )
    }

    // New File in Repo
    if (showNewFileDialog) {
        val defaultPrefix = if (uiState.currentPath.isBlank()) "" else "${uiState.currentPath}/"
        CodeEditorDialog(
            title = "Depoda Yeni Dosya Oluştur",
            initialPath = "${defaultPrefix}yeni_dosya.txt",
            initialContent = "",
            allowPathEdit = true,
            showCommitMessage = true,
            isSaving = uiState.isSavingRepoFile,
            onDismiss = { showNewFileDialog = false },
            onSave = { path, content, msg ->
                viewModel.saveRepoFileChanges(path, content, msg)
                showNewFileDialog = false
            }
        )
    }

    // New Branch Dialog
    if (showNewBranchDialog) {
        var branchName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewBranchDialog = false },
            title = { Text("Yeni Dal (Branch) Oluştur") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "'${uiState.currentBranch}' dalından yeni bir dal türetilecek.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = branchName,
                        onValueChange = { branchName = it.replace(" ", "-") },
                        label = { Text("Dal adı (ör. ozellik/yeni-modul)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.createBranch(branchName)
                        showNewBranchDialog = false
                    },
                    enabled = branchName.isNotBlank()
                ) { Text("Oluştur") }
            },
            dismissButton = {
                TextButton(onClick = { showNewBranchDialog = false }) { Text("İptal") }
            }
        )
    }

    // New PR Dialog
    if (showNewPrDialog) {
        var prTitle by remember { mutableStateOf("") }
        var prBody by remember { mutableStateOf("") }
        var head by remember { mutableStateOf(uiState.currentBranch) }
        var base by remember { mutableStateOf(repo.defaultBranch.ifBlank { "main" }) }
        AlertDialog(
            onDismissRequest = { showNewPrDialog = false },
            title = { Text("Pull Request Oluştur") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = prTitle,
                        onValueChange = { prTitle = it },
                        label = { Text("PR Başlığı") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = head,
                        onValueChange = { head = it },
                        label = { Text("Kaynak Dal (Head)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = base,
                        onValueChange = { base = it },
                        label = { Text("Hedef Dal (Base)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = prBody,
                        onValueChange = { prBody = it },
                        label = { Text("Açıklama") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.createPullRequest(prTitle, prBody, head, base)
                        showNewPrDialog = false
                    },
                    enabled = prTitle.isNotBlank() && head != base
                ) { Text("PR Aç") }
            },
            dismissButton = {
                TextButton(onClick = { showNewPrDialog = false }) { Text("İptal") }
            }
        )
    }

    // Repo ZIP Download Choice Dialog
    if (showZipDownloadMenu) {
        AlertDialog(
            onDismissRequest = { showZipDownloadMenu = false },
            icon = { Icon(Icons.Default.FolderZip, contentDescription = null) },
            title = { Text("Repoyu ZIP Olarak Aktar") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "${repo.fullName} (${uiState.currentBranch}) arşivini nereye aktarmak istersiniz?",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Button(
                        onClick = {
                            showZipDownloadMenu = false
                            viewModel.downloadRepoAsZip(
                                openInWorkspace = true,
                                saveToCloud = false,
                                saveToDevice = false
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("ZIP Çalışma Alanında Aç & Düzenle")
                    }
                    FilledTonalButton(
                        onClick = {
                            showZipDownloadMenu = false
                            viewModel.downloadRepoAsZip(
                                openInWorkspace = false,
                                saveToCloud = true,
                                saveToDevice = false
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Bulut Kasasına Yedekle")
                    }
                    OutlinedButton(
                        onClick = {
                            showZipDownloadMenu = false
                            viewModel.downloadRepoAsZip(
                                openInWorkspace = false,
                                saveToCloud = false,
                                saveToDevice = true
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Cihaza ZIP İndir")
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showZipDownloadMenu = false }) { Text("Kapat") }
            }
        )
    }
}

@Composable
private fun RepoContentRow(
    item: GitHubContentItem,
    onOpen: () -> Unit,
    onDownload: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (item.type == "dir") Icons.Default.Folder else Icons.Default.Description,
                contentDescription = if (item.type == "dir") "Klasör" else "Dosya",
                tint = if (item.type == "dir") MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.type != "dir") {
                    Text(
                        text = formatBytesTr(item.size),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (item.type != "dir") {
                IconButton(onClick = onDownload) {
                    Icon(
                        Icons.Default.Download,
                        contentDescription = "${item.name} dosyasını indir"
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Default.DeleteOutline,
                        contentDescription = "${item.name} dosyasını sil",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f))
}

@Composable
private fun WorkflowRunCard(
    run: GitHubWorkflowRun,
    onRerun: () -> Unit,
    onOpenBrowser: () -> Unit
) {
    val (statusLabel, containerColor, contentColor) = when (run.status.lowercase()) {
        "queued", "waiting", "pending" -> Triple(
            "Sırada",
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer
        )
        "in_progress" -> Triple(
            "Derleniyor",
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer
        )
        "completed" -> when (run.conclusion?.lowercase()) {
            "success" -> Triple(
                "Başarılı",
                MaterialTheme.colorScheme.primaryContainer,
                MaterialTheme.colorScheme.onPrimaryContainer
            )
            "failure", "timed_out", "startup_failure" -> Triple(
                "Hatalı",
                MaterialTheme.colorScheme.errorContainer,
                MaterialTheme.colorScheme.onErrorContainer
            )
            "cancelled" -> Triple(
                "İptal Edildi",
                MaterialTheme.colorScheme.surfaceVariant,
                MaterialTheme.colorScheme.onSurfaceVariant
            )
            else -> Triple(
                run.conclusion ?: "Tamamlandı",
                MaterialTheme.colorScheme.surfaceVariant,
                MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        else -> Triple(
            run.status.ifBlank { "Bilinmiyor" },
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("workflow_run_card_${run.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${run.name?.takeIf { it.isNotBlank() } ?: "Derleme"} #${run.runNumber}",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Dal: ${run.headBranch ?: "main"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                StatusPill(
                    text = statusLabel,
                    containerColor = containerColor,
                    contentColor = contentColor
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FilledTonalButton(
                    onClick = onRerun,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("workflow_rerun_button_${run.id}")
                ) {
                    Icon(
                        Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Tekrar Derle")
                }
                OutlinedButton(
                    onClick = onOpenBrowser,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("workflow_open_browser_button_${run.id}")
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("GitHub'da Aç")
                }
            }
        }
    }
}

