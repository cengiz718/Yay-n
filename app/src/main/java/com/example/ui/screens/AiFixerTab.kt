package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.example.data.model.AiDetectedFix
import com.example.data.model.AiFixRecord
import com.example.data.model.FixSeverity
import com.example.ui.LocalVaultUiState
import com.example.ui.GitVaultUiState
import com.example.ui.GitVaultViewModel
import com.example.ui.components.SelectTargetRepoDialog
import com.example.ui.components.StatusPill
import com.example.ui.theme.MonoFontFamily

@Composable
fun AiFixerTab(
    uiState: GitVaultUiState,
    aiHistoryState: LocalVaultUiState<List<AiFixRecord>>,
    viewModel: GitVaultViewModel
) {
    var showRepoChooseDialog by remember { mutableStateOf(false) }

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
                                Icon(Icons.Default.Psychology, contentDescription = null)
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Yapay Zeka Otomatik Onarım",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "Hataları bulur, Türkçe açıklar ve tek dokunuşla düzeltir",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Target Mode Selector
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        FilterChip(
                            selected = uiState.aiTargetMode == "REPO",
                            onClick = { viewModel.setAiTargetMode("REPO") },
                            label = {
                                Text(
                                    uiState.selectedRepo?.name ?: uiState.repos.firstOrNull()?.name ?: "GitHub Depo",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = { Icon(Icons.Default.Hub, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = uiState.aiTargetMode == "ZIP",
                            onClick = { viewModel.setAiTargetMode("ZIP") },
                            label = { Text("ZIP Alanı (${uiState.zipEntries.size})") },
                            leadingIcon = { Icon(Icons.Default.FolderZip, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (uiState.aiTargetMode == "REPO" && uiState.repos.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            val activeRepo = uiState.selectedRepo ?: uiState.repos.first()
                            Text(
                                text = "Hedef: ${activeRepo.fullName} (${uiState.currentBranch})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = { showRepoChooseDialog = true },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("Depo Değiştir")
                            }
                        }
                    }

                    OutlinedTextField(
                        value = uiState.aiGoalHint,
                        onValueChange = viewModel::updateAiGoalHint,
                        label = { Text("Özel YZ Odak Notu (isteğe bağlı)") },
                        placeholder = { Text("Örn: Null güvenliği, sözdizimi ve performans hatalarını düzelt") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_goal_input")
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        AssistChip(
                            onClick = { viewModel.updateAiGoalHint("Tüm kritik bug, sözdizimi ve null güvenliği hatalarını bul ve düzelt") },
                            label = { Text("Tam Tarama") }
                        )
                        AssistChip(
                            onClick = { viewModel.updateAiGoalHint("Güvenlik açıklarını, sızıntıları ve try/catch eksiklerini onar") },
                            label = { Text("Güvenlik") }
                        )
                        AssistChip(
                            onClick = { viewModel.updateAiGoalHint("Performans darboğazlarını ve gereksiz bellek kullanımını optimize et") },
                            label = { Text("Performans") }
                        )
                    }

                    Button(
                        onClick = {
                            if (uiState.aiTargetMode == "ZIP") {
                                viewModel.startAiScanForZipWorkspace()
                            } else {
                                viewModel.startAiScanForSelectedRepo()
                            }
                        },
                        enabled = !uiState.isAiScanning,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("start_ai_scan_button")
                    ) {
                        if (uiState.isAiScanning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(10.dp))
                            Text("Yapay Zeka Kodları Analiz Ediyor...")
                        } else {
                            Icon(Icons.Default.AutoFixHigh, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Hataları Tara ve Otomatik Onarım Üret")
                        }
                    }
                }
            }
        }

        if (uiState.aiError != null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = uiState.aiError,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        }

        if (uiState.aiOverallSummary != null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "YZ Analiz Özeti",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = uiState.aiOverallSummary,
                            style = MaterialTheme.typography.bodyLarge
                        )
                        val pendingCount = uiState.aiFixes.count { !it.applied }
                        if (pendingCount > 1) {
                            Button(
                                onClick = { viewModel.applyAllAiFixes() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("apply_all_ai_fixes_button")
                            ) {
                                Icon(Icons.Default.DoneAll, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Tümünü Otomatik Düzelt ve Pushla ($pendingCount)")
                            }
                        }
                    }
                }
            }
        }

        if (uiState.aiFixes.isNotEmpty()) {
            items(uiState.aiFixes, key = { it.id }) { fix ->
                AiFixCard(
                    fix = fix,
                    isZipMode = uiState.aiTargetMode == "ZIP",
                    onApply = { viewModel.applySingleAiFix(fix) }
                )
            }
        }

        item {
            Text(
                text = "Bulut YZ Onarım Geçmişi",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        when (aiHistoryState) {
            is LocalVaultUiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp))
                    }
                }
            }
            is LocalVaultUiState.Error -> {
                item {
                    Text(
                        text = aiHistoryState.message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            is LocalVaultUiState.Success -> {
                if (aiHistoryState.data.isEmpty()) {
                    item {
                        Text(
                            text = "Henüz kaydedilmiş otomatik onarım geçmişi yok.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(aiHistoryState.data, key = { it.id }) { record ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = record.filePath,
                                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    StatusPill(
                                        text = if (record.appliedToGitHub) "Pushlandı" else "ZIP Güncellendi",
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                                Text(
                                    text = "${record.repoFullName} (${record.branch})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = record.issueSummary,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRepoChooseDialog) {
        SelectTargetRepoDialog(
            title = "YZ Taraması İçin Depo Seç",
            repos = uiState.repos,
            onDismiss = { showRepoChooseDialog = false },
            onSelect = { repo, _ ->
                viewModel.selectRepository(repo)
                viewModel.startAiScanForSelectedRepo(repo)
            }
        )
    }
}

@Composable
private fun AiFixCard(
    fix: AiDetectedFix,
    isZipMode: Boolean,
    onApply: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    val (sevBg, sevFg) = when (fix.severity) {
        FixSeverity.CRITICAL, FixSeverity.HIGH ->
            MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        FixSeverity.MEDIUM ->
            MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        FixSeverity.LOW ->
            MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            1.dp,
            if (fix.applied) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
        ),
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
                StatusPill(
                    text = fix.severity.labelTr,
                    containerColor = sevBg,
                    contentColor = sevFg
                )
                Text(
                    text = fix.filePath,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp)
                )
            }

            Text(text = fix.issueTitle, style = MaterialTheme.typography.titleMedium)
            Text(
                text = fix.explanationTr,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedButton(
                onClick = { expanded = !expanded },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(if (expanded) "Kod Önizlemesini Gizle" else "Düzeltilmiş Kodu İncele")
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (fix.originalSnippet.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text("Hatalı Bölüm:", style = MaterialTheme.typography.labelMedium)
                                Text(
                                    text = fix.originalSnippet,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily)
                                )
                            }
                        }
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text("Düzeltilmiş Tam Kod:", style = MaterialTheme.typography.labelMedium)
                            Text(
                                text = fix.fixedFullContent.take(2500),
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily)
                            )
                        }
                    }
                }
            }

            Button(
                onClick = onApply,
                enabled = !fix.applied && !fix.applying,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("apply_fix_${fix.filePath}")
            ) {
                if (fix.applying) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Uygulanıyor...")
                } else if (fix.applied) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (isZipMode) "ZIP İçinde Güncellendi" else "GitHub'a Pushlandı")
                } else {
                    Icon(Icons.Default.AutoFixHigh, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (isZipMode) "ZIP Dosyasını Otomatik Düzelt" else "Otomatik Düzelt ve Pushla")
                }
            }
        }
    }
}
