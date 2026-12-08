package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ZipEntryItem
import com.example.ui.GitVaultUiState
import com.example.ui.GitVaultViewModel
import com.example.ui.components.CodeEditorDialog
import com.example.ui.components.SelectTargetRepoDialog
import com.example.ui.components.StatusPill
import com.example.ui.components.formatBytesTr
import com.example.ui.theme.MonoFontFamily

@Composable
fun ZipFilesTab(
    uiState: GitVaultUiState,
    viewModel: GitVaultViewModel,
    onTriggerAiScanForZip: () -> Unit
) {
    var showNewEntryDialog by remember { mutableStateOf(false) }
    var showRepoPushDialog by remember { mutableStateOf(false) }

    val openZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.openZipFromDevice(uri)
        }
    }

    val openMultipleFilesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            viewModel.addOrUpdateFilesFromDevice(uris)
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
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ZIP & Dosya Çalışma Alanı",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "${uiState.workspaceName} • ${uiState.zipEntries.size} dosya",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        StatusPill(
                            text = formatBytesTr(uiState.zipEntries.sumOf { it.sizeBytes }),
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = {
                                openZipLauncher.launch(
                                    arrayOf("application/zip", "application/x-zip-compressed", "*/*")
                                )
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("open_zip_button")
                        ) {
                            Icon(Icons.Default.FolderZip, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("ZIP Aç")
                        }
                        FilledTonalButton(
                            onClick = { openMultipleFilesLauncher.launch(arrayOf("*/*")) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("add_normal_files_button")
                        ) {
                            Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Dosya Ekle")
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        OutlinedButton(
                            onClick = { showNewEntryDialog = true },
                            modifier = Modifier.testTag("new_zip_text_file_button")
                        ) {
                            Icon(Icons.Default.NoteAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Yeni Dosya")
                        }
                        OutlinedButton(
                            onClick = { viewModel.exportWorkspaceZipToDevice() },
                            enabled = uiState.zipEntries.isNotEmpty(),
                            modifier = Modifier.testTag("download_workspace_zip_button")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("ZIP İndir")
                        }
                        OutlinedButton(
                            onClick = { viewModel.shareWorkspaceZip() },
                            enabled = uiState.zipEntries.isNotEmpty(),
                            modifier = Modifier.testTag("share_workspace_zip_button")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Paylaş")
                        }
                        FilledTonalButton(
                            onClick = { showRepoPushDialog = true },
                            enabled = uiState.zipEntries.isNotEmpty(),
                            modifier = Modifier.testTag("push_zip_to_github_button")
                        ) {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("GitHub'a Pushla")
                        }
                        FilledTonalButton(
                            onClick = { viewModel.saveWorkspaceToLocalVault("ZIP Çalışma Alanından Aktarıldı") },
                            enabled = uiState.zipEntries.isNotEmpty(),
                            modifier = Modifier.testTag("save_zip_to_local_button")
                        ) {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Yerel Kasaya Kaydet")
                        }
                        FilledTonalButton(
                            onClick = onTriggerAiScanForZip,
                            enabled = uiState.zipEntries.isNotEmpty(),
                            modifier = Modifier.testTag("ai_scan_zip_button")
                        ) {
                            Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("YZ Hata Tara")
                        }
                    }

                    if (uiState.isZipBusy || uiState.uploadProgressText != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (uiState.uploadProgressText != null) {
                                Text(
                                    text = uiState.uploadProgressText,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }

        if (uiState.zipEntries.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.FolderZip,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = "Çalışma Alanı Henüz Boş",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Cihazınızdan bir .zip arşivi veya normal dosyalar seçin, içeriklerini güncelleyin, yapay zeka ile hataları onarın, ardından doğrudan GitHub'a veya yerel kasaya kaydedin.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(uiState.zipEntries, key = { it.path }) { entry ->
                ZipEntryRow(
                    entry = entry,
                    onEdit = { viewModel.openZipEntryEditor(entry) },
                    onDownload = { viewModel.exportSingleZipEntryToDevice(entry) },
                    onDelete = { viewModel.removeZipEntry(entry.path) }
                )
            }
        }
    }

    val editingEntry = uiState.editingZipEntry
    if (editingEntry != null) {
        CodeEditorDialog(
            title = "Dosyayı Güncelle",
            initialPath = editingEntry.path,
            initialContent = if (editingEntry.isLikelyText) editingEntry.decodeText() else "[İkili dosya — metin olarak düzenlenemez]",
            allowPathEdit = true,
            showCommitMessage = false,
            isSaving = false,
            onDismiss = { viewModel.dismissZipEntryEditor() },
            onSave = { path, content, _ ->
                viewModel.saveOrAddZipTextEntry(path, content)
            }
        )
    }

    if (showNewEntryDialog) {
        CodeEditorDialog(
            title = "Çalışma Alanına Yeni Dosya Ekle",
            initialPath = "src/Main.kt",
            initialContent = "",
            allowPathEdit = true,
            showCommitMessage = false,
            isSaving = false,
            onDismiss = { showNewEntryDialog = false },
            onSave = { path, content, _ ->
                viewModel.saveOrAddZipTextEntry(path, content)
                showNewEntryDialog = false
            }
        )
    }

    if (showRepoPushDialog) {
        SelectTargetRepoDialog(
            title = "Çalışma Alanını GitHub'a Pushla",
            repos = uiState.repos,
            onDismiss = { showRepoPushDialog = false },
            onSelect = { repo, branch ->
                viewModel.uploadWorkspaceToGitHubRepo(
                    targetRepo = repo,
                    branch = branch,
                    commitPrefix = "GitVault ZIP/Dosya Güncellemesi"
                )
            }
        )
    }
}

@Composable
private fun ZipEntryRow(
    entry: ZipEntryItem,
    onEdit: () -> Unit,
    onDownload: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = entry.isLikelyText, onClick = onEdit)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Description,
                contentDescription = "Arşiv dosyası",
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.path,
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${formatBytesTr(entry.sizeBytes)} • ${if (entry.isLikelyText) "Düzenlenebilir" else "İkili (Binary)"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (entry.isLikelyText) {
                IconButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = "${entry.path} dosyasını düzenle")
                }
            }
            IconButton(onClick = onDownload) {
                Icon(Icons.Default.Download, contentDescription = "${entry.path} dosyasını indir")
            }
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Default.DeleteOutline,
                    contentDescription = "${entry.path} dosyasını kaldır",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}
