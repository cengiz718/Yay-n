package com.example.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.AiProviderOption
import com.example.data.model.GeneratedProjectFile
import com.example.data.model.ProjectTemplateType
import com.example.ui.GitVaultUiState
import com.example.ui.GitVaultViewModel
import com.example.ui.components.CodeEditorDialog
import com.example.ui.components.SelectTargetRepoDialog
import com.example.ui.components.StatusPill
import com.example.ui.theme.MonoFontFamily

@Composable
fun AiStudioTab(
    uiState: GitVaultUiState,
    viewModel: GitVaultViewModel,
    onOpenSettings: () -> Unit
) {
    var showCreateAndBuildDialog by remember { mutableStateOf(false) }
    var showPushExistingDialog by remember { mutableStateOf(false) }
    val activeProvider = uiState.settings.preferredAiProvider
    val needsExternalKey = activeProvider.requiresUserKey &&
        uiState.settings.keyForProvider(activeProvider).isBlank()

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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null)
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "YZ Program Üretim Stüdyosu",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "Programı üretin, dosyaları inceleyin ve GitHub'da derleyin",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Provider Selection (Google AI Studio / ChatGPT / DeepSeek / Claude)
                    Text(
                        text = "Yapay Zeka Motoru",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        AiProviderOption.entries.forEach { provider ->
                            FilterChip(
                                selected = activeProvider == provider,
                                onClick = { viewModel.selectAiProvider(provider) },
                                label = { Text(provider.displayNameTr) },
                                modifier = Modifier.testTag("provider_chip_${provider.name}")
                            )
                        }
                    }

                    if (needsExternalKey) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f),
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.padding(10.dp)
                            ) {
                                Text(
                                    text = "${activeProvider.displayNameTr} için API anahtarı gerekli (veya Gemini seçin).",
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = onOpenSettings) {
                                    Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Anahtar Gir")
                                }
                            }
                        }
                    }

                    // Target Template Selector
                    Text(
                        text = "Proje & Derleme Şablonu",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        ProjectTemplateType.entries.forEach { template ->
                            FilterChip(
                                selected = uiState.studioTemplate == template,
                                onClick = { viewModel.selectStudioTemplate(template) },
                                label = { Text(template.labelTr) },
                                modifier = Modifier.testTag("template_chip_${template.name}")
                            )
                        }
                    }

                    OutlinedTextField(
                        value = uiState.studioPrompt,
                        onValueChange = viewModel::updateStudioPrompt,
                        label = { Text("Üretilecek Programı Tarif Edin") },
                        placeholder = { Text("Örn: Türkçe arayüzlü görev & bütçe takip Android Compose uygulaması üret") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_prompt_input")
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        AssistChip(
                            onClick = {
                                viewModel.selectStudioTemplate(ProjectTemplateType.ANDROID_COMPOSE)
                                viewModel.updateStudioPrompt("Türkçe arayüzlü, görev ekleme ve istatistik ekranlı modern bir Android Jetpack Compose uygulaması üret.")
                            },
                            label = { Text("Android Görev App") }
                        )
                        AssistChip(
                            onClick = {
                                viewModel.selectStudioTemplate(ProjectTemplateType.WEB_APP)
                                viewModel.updateStudioPrompt("Canva tarzı modern koyu temalı, döviz ve kripto dönüştürücü tek sayfa web uygulaması üret.")
                            },
                            label = { Text("Web Dönüştürücü") }
                        )
                        AssistChip(
                            onClick = {
                                viewModel.selectStudioTemplate(ProjectTemplateType.PYTHON_APP)
                                viewModel.updateStudioPrompt("FastAPI ile REST API sunan, JSON doğrulamalı ve testli bir Python mikroservisi üret.")
                            },
                            label = { Text("Python API") }
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = { viewModel.generateStudioProject(refineExisting = false) },
                            enabled = !uiState.isStudioGenerating && uiState.studioPrompt.isNotBlank(),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("studio_generate_button")
                        ) {
                            if (uiState.isStudioGenerating) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Üretiliyor...")
                            } else {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Programı Üret")
                            }
                        }

                        if (uiState.studioResult != null) {
                            FilledTonalButton(
                                onClick = { viewModel.generateStudioProject(refineExisting = true) },
                                enabled = !uiState.isStudioGenerating && uiState.studioPrompt.isNotBlank(),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .height(50.dp)
                                    .testTag("studio_refine_button")
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Geliştir")
                            }
                        }
                    }
                }
            }
        }

        if (uiState.uploadProgressText != null || uiState.isActionBusy) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = uiState.uploadProgressText ?: "GitHub işlemi sürüyor...",
                            style = MaterialTheme.typography.labelLarge
                        )
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }

        if (uiState.studioError != null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = uiState.studioError,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        }

        val generated = uiState.studioResult
        if (generated != null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                    ),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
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
                            Text(
                                text = generated.suggestedRepoName,
                                style = MaterialTheme.typography.titleLarge.copy(fontFamily = MonoFontFamily),
                                fontWeight = FontWeight.Bold
                            )
                            StatusPill(
                                text = "${generated.files.size} Dosya",
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                        Text(
                            text = generated.projectSummaryTr,
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text(
                            text = "Derleme: ${generated.buildInstructionsTr}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Button(
                            onClick = { showCreateAndBuildDialog = true },
                            enabled = !uiState.isActionBusy,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("studio_create_repo_compile_button")
                        ) {
                            Icon(Icons.Default.RocketLaunch, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Yeni Repo Oluştur, Pushla ve GitHub'da Derle")
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            FilledTonalButton(
                                onClick = { showPushExistingDialog = true },
                                enabled = !uiState.isActionBusy && uiState.repos.isNotEmpty(),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Mevcut Repoda Derle")
                            }
                            OutlinedButton(
                                onClick = { viewModel.sendStudioProjectToZipWorkspace() },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.FolderZip, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("ZIP Alanına Aktar")
                            }
                        }
                    }
                }
            }

            items(generated.files, key = { it.path }) { file ->
                StudioFileCard(
                    file = file,
                    onClick = { viewModel.openStudioFileEditor(file) }
                )
            }
        }
    }

    val editingFile = uiState.editingStudioFile
    if (editingFile != null) {
        CodeEditorDialog(
            title = "Üretilen Dosyayı İncele / Düzenle",
            initialPath = editingFile.path,
            initialContent = editingFile.content,
            allowPathEdit = true,
            showCommitMessage = false,
            isSaving = false,
            onDismiss = { viewModel.dismissStudioFileEditor() },
            onSave = { path, content, _ ->
                viewModel.saveStudioFileEdit(path, content)
            }
        )
    }

    val currentGenerated = uiState.studioResult
    if (showCreateAndBuildDialog && currentGenerated != null) {
        var repoName by remember(currentGenerated.suggestedRepoName) {
            mutableStateOf(currentGenerated.suggestedRepoName)
        }
        var isPrivate by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showCreateAndBuildDialog = false },
            icon = { Icon(Icons.Default.AddCircle, contentDescription = null) },
            title = { Text("GitHub'da Oluştur ve Derle") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Tüm üretilen dosyalar (${currentGenerated.files.size} dosya) ve GitHub Actions CI iş akışı cengiz718 hesabınızda oluşturulacak yeni depoya pushlanacaktır.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = repoName,
                        onValueChange = { repoName = it.replace(" ", "-") },
                        label = { Text("Yeni Repo Adı") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Özel Repo (Private)")
                        Switch(checked = isPrivate, onCheckedChange = { isPrivate = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.createRepoAndCompileStudioProject(repoName, isPrivate)
                        showCreateAndBuildDialog = false
                    },
                    enabled = repoName.isNotBlank()
                ) { Text("Pushla & Derle") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateAndBuildDialog = false }) { Text("İptal") }
            }
        )
    }

    if (showPushExistingDialog) {
        SelectTargetRepoDialog(
            title = "Üretilen Projeyi Mevcut Repoda Derle",
            repos = uiState.repos,
            onDismiss = { showPushExistingDialog = false },
            onSelect = { repo, branch ->
                viewModel.pushStudioProjectToExistingRepo(repo, branch)
            }
        )
    }
}

@Composable
private fun StudioFileCard(
    file: GeneratedProjectFile,
    onClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Code,
                contentDescription = "Üretilen dosya",
                tint = if (file.path.startsWith(".github/workflows")) {
                    MaterialTheme.colorScheme.secondary
                } else {
                    MaterialTheme.colorScheme.primary
                }
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = file.path,
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${file.descriptionTr} • ${file.content.lines().size} satır",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Default.Edit,
                contentDescription = "Düzenle",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
