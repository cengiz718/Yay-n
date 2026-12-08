package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.AiProviderOption
import com.example.core.GitHubSettings
import com.example.data.model.GitHubRepo
import com.example.ui.theme.MonoFontFamily

fun formatBytesTr(bytes: Long): String {
    return when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${(bytes / 1024.0).let { "%.1f".format(it) }} KB"
        else -> "${(bytes / (1024.0 * 1024.0)).let { "%.2f".format(it) }} MB"
    }
}

@Composable
fun StatusPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = containerColor,
        contentColor = contentColor,
        shape = RoundedCornerShape(50),
        modifier = modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun GitHubSettingsDialog(
    currentSettings: GitHubSettings,
    onDismiss: () -> Unit,
    onSave: (
        username: String,
        token: String,
        preferredProvider: AiProviderOption,
        openAiKey: String,
        deepSeekKey: String,
        claudeKey: String,
        geminiKey: String
    ) -> Unit
) {
    var username by remember { mutableStateOf(currentSettings.username) }
    var token by remember { mutableStateOf(currentSettings.personalAccessToken) }
    var openAiKey by remember { mutableStateOf(currentSettings.openAiApiKey) }
    var deepSeekKey by remember { mutableStateOf(currentSettings.deepSeekApiKey) }
    var claudeKey by remember { mutableStateOf(currentSettings.claudeApiKey) }
    var geminiKey by remember { mutableStateOf(currentSettings.geminiApiKey) }
    var selectedProvider by remember { mutableStateOf(currentSettings.preferredAiProvider) }
    var providerMenuExpanded by remember { mutableStateOf(false) }
    var showSecrets by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Key, contentDescription = "GitHub ve YZ ayarları") },
        title = { Text("GitHub & YZ Stüdyo Ayarları") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = "Varsayılan profil olarak cengiz718 tanımlıdır. Repo oluşturmak, commit atmak ve GitHub Actions derlemelerini yönetmek için GitHub Token (PAT) girin.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("GitHub Kullanıcı Adı") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("github_username_input")
                )
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    label = { Text("GitHub Token (PAT)") },
                    placeholder = { Text("ghp_... veya github_pat_...") },
                    singleLine = true,
                    visualTransformation = if (showSecrets) VisualTransformation.None else PasswordVisualTransformation(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("github_token_input")
                )
                Text(
                    text = "Yapay zekâ sağlayıcısı ve API anahtarları",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedButton(onClick = { providerMenuExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Aktif sağlayıcı: ${selectedProvider.displayNameTr}")
                }
                DropdownMenu(expanded = providerMenuExpanded, onDismissRequest = { providerMenuExpanded = false }) {
                    AiProviderOption.entries.forEach { provider ->
                        DropdownMenuItem(text = { Text(provider.displayNameTr) }, onClick = {
                            selectedProvider = provider
                            providerMenuExpanded = false
                        })
                    }
                }
                OutlinedTextField(
                    value = openAiKey,
                    onValueChange = { openAiKey = it },
                    label = { Text("OpenAI (ChatGPT) API Key") },
                    placeholder = { Text("sk-...") },
                    singleLine = true,
                    visualTransformation = if (showSecrets) VisualTransformation.None else PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = deepSeekKey,
                    onValueChange = { deepSeekKey = it },
                    label = { Text("DeepSeek API Key") },
                    placeholder = { Text("sk-...") },
                    singleLine = true,
                    visualTransformation = if (showSecrets) VisualTransformation.None else PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = claudeKey,
                    onValueChange = { claudeKey = it },
                    label = { Text("Anthropic Claude API Key") },
                    placeholder = { Text("sk-ant-...") },
                    singleLine = true,
                    visualTransformation = if (showSecrets) VisualTransformation.None else PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = geminiKey,
                    onValueChange = { geminiKey = it },
                    label = { Text("Google Gemini API Key") },
                    placeholder = { Text("Google AI Studio anahtarı") },
                    singleLine = true,
                    visualTransformation = if (showSecrets) VisualTransformation.None else PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth().testTag("gemini_api_key_input")
                )
                Text("Anahtar oluştur: https://aistudio.google.com/apikey", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(
                        checked = showSecrets,
                        onCheckedChange = { showSecrets = it }
                    )
                    Text(
                        text = "Anahtar karakterlerini göster",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        username,
                        token,
                        selectedProvider,
                        openAiKey,
                        deepSeekKey,
                        claudeKey,
                        geminiKey
                    )
                    onDismiss()
                },
                modifier = Modifier.testTag("save_github_settings_button")
            ) {
                Text("Kaydet")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("İptal")
            }
        }
    )
}

@Composable
fun CreateRepoDialog(
    hasWorkspaceFiles: Boolean,
    workspaceFileCount: Int,
    onDismiss: () -> Unit,
    onCreate: (name: String, desc: String, isPrivate: Boolean, autoInit: Boolean, uploadWorkspace: Boolean) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var isPrivate by remember { mutableStateOf(false) }
    var autoInit by remember { mutableStateOf(true) }
    var uploadWorkspace by remember { mutableStateOf(hasWorkspaceFiles) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.AddCircle, contentDescription = "Yeni repo") },
        title = { Text("Yeni GitHub Deposu Oluştur") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.replace(" ", "-") },
                    label = { Text("Repo Adı (ör. yeni-projem)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_repo_name_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Açıklama (isteğe bağlı)") },
                    maxLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_repo_desc_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (isPrivate) Icons.Default.Lock else Icons.Default.Public,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(if (isPrivate) "Özel (Private)" else "Herkese Açık (Public)")
                    }
                    Switch(checked = isPrivate, onCheckedChange = { isPrivate = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = autoInit, onCheckedChange = { autoInit = it })
                    Text("README.md ile başlat", style = MaterialTheme.typography.bodyMedium)
                }
                if (hasWorkspaceFiles) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(10.dp)
                        ) {
                            Checkbox(
                                checked = uploadWorkspace,
                                onCheckedChange = { uploadWorkspace = it }
                            )
                            Column {
                                Text(
                                    text = "ZIP çalışma alanını hemen yükle",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Text(
                                    text = "$workspaceFileCount dosya yeni repoya aktarılacak",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onCreate(name, description, isPrivate, autoInit, uploadWorkspace)
                        onDismiss()
                    }
                },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("confirm_create_repo_button")
            ) {
                Text("Oluştur")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("İptal") }
        }
    )
}

@Composable
fun CodeEditorDialog(
    title: String,
    initialPath: String,
    initialContent: String,
    allowPathEdit: Boolean,
    showCommitMessage: Boolean,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (path: String, content: String, commitMessage: String) -> Unit
) {
    var path by remember(initialPath) { mutableStateOf(initialPath) }
    var content by remember(initialContent) { mutableStateOf(initialContent) }
    var commitMessage by remember(initialPath) {
        mutableStateOf("GitVault: ${initialPath.ifBlank { "dosya" }} güncellendi")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Code, contentDescription = "Kod düzenleyici") },
        title = { Text(title) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = path,
                    onValueChange = { path = it },
                    enabled = allowPathEdit,
                    label = { Text("Dosya Yolu") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Dosya İçeriği") },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                    minLines = 8,
                    maxLines = 14,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("code_editor_content_input")
                )
                if (showCommitMessage) {
                    OutlinedTextField(
                        value = commitMessage,
                        onValueChange = { commitMessage = it },
                        label = { Text("Commit Mesajı") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(path, content, commitMessage) },
                enabled = path.isNotBlank() && !isSaving,
                modifier = Modifier.testTag("save_code_editor_button")
            ) {
                Text(if (isSaving) "Kaydediliyor..." else if (showCommitMessage) "Commit & Push" else "Kaydet")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) { Text("Kapat") }
        }
    )
}

@Composable
fun SelectTargetRepoDialog(
    title: String,
    repos: List<GitHubRepo>,
    onDismiss: () -> Unit,
    onSelect: (repo: GitHubRepo, branch: String) -> Unit
) {
    var selected by remember { mutableStateOf(repos.firstOrNull()) }
    var branchOverride by remember(selected) {
        mutableStateOf(selected?.defaultBranch?.ifBlank { "main" } ?: "main")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.CloudUpload, contentDescription = "Hedef depo seç") },
        title = { Text(title) },
        text = {
            if (repos.isEmpty()) {
                Text("Önce Depolar sekmesinden repolarınızı yükleyin veya yeni bir repo oluşturun.")
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 240.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(repos, key = { it.id }) { repo ->
                            val isChosen = selected?.id == repo.id
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isChosen) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    }
                                ),
                                border = if (isChosen) {
                                    BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                } else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selected = repo
                                        branchOverride = repo.defaultBranch.ifBlank { "main" }
                                    }
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = repo.fullName,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = "Dal: ${repo.defaultBranch}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    OutlinedTextField(
                        value = branchOverride,
                        onValueChange = { branchOverride = it },
                        label = { Text("Hedef Dal (Branch)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val repo = selected ?: return@Button
                    onSelect(repo, branchOverride.ifBlank { repo.defaultBranch })
                    onDismiss()
                },
                enabled = selected != null,
                modifier = Modifier.testTag("confirm_target_repo_button")
            ) {
                Text("Pushla")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("İptal") }
        }
    )
}
