package com.example.data.repository

import android.util.Base64
import com.example.data.model.AiFixRecord
import com.example.data.model.CloudTransfer
import com.example.data.model.FixSeverity
import com.example.data.model.TransferType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/** Device-local temporary storage; no server or cross-device synchronization. */
class CloudVaultRepository {
    private val transfers = MutableStateFlow<List<CloudTransfer>>(emptyList())
    private val fixes = MutableStateFlow<List<AiFixRecord>>(emptyList())

    fun observeTransfers(userId: String): Flow<List<CloudTransfer>> = transfers.asStateFlow()
    fun observeAiFixes(userId: String): Flow<List<AiFixRecord>> = fixes.asStateFlow()

    suspend fun uploadToCloudVault(title: String, fileName: String, transferType: TransferType,
        mimeType: String, bytes: ByteArray, entryCount: Int, sourceRepo: String? = null,
        notes: String? = null): Result<String> = runCatching {
        require(bytes.size <= MAX_CLOUD_BYTES) { "Dosya boyutu yerel kasa sınırını aşıyor." }
        val code = "LV" + UUID.randomUUID().toString().replace("-", "").take(6).uppercase()
        val now = System.currentTimeMillis()
        transfers.value = listOf(CloudTransfer(
            id = UUID.randomUUID().toString(), title = title.take(120), fileName = fileName.take(180),
            transferType = transferType.name, mimeType = mimeType, sizeBytes = bytes.size.toLong(),
            contentBase64 = Base64.encodeToString(bytes, Base64.NO_WRAP),
            entryCount = entryCount.coerceAtLeast(1).toLong(), shareCode = code, sourceRepo = sourceRepo,
            notes = notes, createdAt = now, updatedAt = now
        )) + transfers.value
        code
    }

    suspend fun updateCloudTransferContent(transferId: String, title: String, fileName: String,
        bytes: ByteArray, entryCount: Int, notes: String?): Result<Unit> = runCatching {
        require(bytes.size <= MAX_CLOUD_BYTES) { "Dosya boyutu yerel kasa sınırını aşıyor." }
        transfers.value = transfers.value.map { item -> if (item.id == transferId) item.copy(
            title = title.take(120), fileName = fileName.take(180), sizeBytes = bytes.size.toLong(),
            contentBase64 = Base64.encodeToString(bytes, Base64.NO_WRAP),
            entryCount = entryCount.coerceAtLeast(1).toLong(), notes = notes, updatedAt = System.currentTimeMillis()
        ) else item }
    }

    suspend fun deleteTransfer(transferId: String): Result<Unit> = runCatching {
        transfers.value = transfers.value.filterNot { it.id == transferId }
    }

    suspend fun recordAiFix(repoFullName: String, branch: String, filePath: String, issueSummary: String,
        fixSummary: String, severity: FixSeverity, appliedToGitHub: Boolean, commitSha: String? = null): Result<String> = runCatching {
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        fixes.value = listOf(AiFixRecord(id = id, repoFullName = repoFullName, branch = branch,
            filePath = filePath, issueSummary = issueSummary, fixSummary = fixSummary,
            severity = severity.name, appliedToGitHub = appliedToGitHub, commitSha = commitSha,
            createdAt = now, updatedAt = now)) + fixes.value
        id
    }

    fun decodeTransferBytes(transfer: CloudTransfer): ByteArray =
        if (transfer.contentBase64.isBlank()) ByteArray(0) else Base64.decode(transfer.contentBase64, Base64.DEFAULT)

    companion object { const val MAX_CLOUD_BYTES = 650_000 }
}
