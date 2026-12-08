package com.example.data.repository

import android.content.Context
import android.util.Base64
import androidx.room.Room
import com.example.data.local.AiFixEntity
import com.example.data.local.LocalVaultDatabase
import com.example.data.local.TransferEntity
import com.example.data.model.AiFixRecord
import com.example.data.model.FixSeverity
import com.example.data.model.LocalTransfer
import com.example.data.model.TransferType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.SecureRandom
import java.util.UUID

/**
 * Persistent device-local storage. Metadata is stored in Room; transfer bytes are
 * stored as private app files. Nothing is uploaded or synchronized to a server.
 */
class LocalVaultRepository(context: Context) {
    private val appContext = context.applicationContext
    private val dao = Room.databaseBuilder(
        appContext,
        LocalVaultDatabase::class.java,
        "gitvault_local_vault.db"
    ).build().localVaultDao()
    private val transferDirectory = File(appContext.filesDir, "local-vault/transfers")

    fun observeTransfers(userId: String): Flow<List<LocalTransfer>> =
        dao.observeTransfers(userId).map { entities ->
            withContext(Dispatchers.IO) { entities.mapNotNull(::toModel) }
        }

    fun observeAiFixes(userId: String): Flow<List<AiFixRecord>> =
        dao.observeAiFixes(userId).map { entities ->
            entities.map { entity ->
                AiFixRecord(
                    id = entity.id,
                    userId = entity.userId,
                    repoFullName = entity.repoFullName,
                    branch = entity.branch,
                    filePath = entity.filePath,
                    issueSummary = entity.issueSummary,
                    fixSummary = entity.fixSummary,
                    severity = entity.severity,
                    appliedToGitHub = entity.appliedToGitHub,
                    commitSha = entity.commitSha,
                    createdAt = entity.createdAt,
                    updatedAt = entity.updatedAt
                )
            }
        }

    suspend fun uploadToLocalVault(
        userId: String,
        title: String,
        fileName: String,
        transferType: TransferType,
        mimeType: String,
        bytes: ByteArray,
        entryCount: Int,
        sourceRepo: String? = null,
        notes: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(userId.isNotBlank()) { "Yerel kasa kullanıcı profili boş olamaz." }
            require(bytes.size <= MAX_CLOUD_BYTES) { "Dosya boyutu yerel kasa sınırını aşıyor." }
            transferDirectory.mkdirs()
            val id = UUID.randomUUID().toString()
            val code = createUniqueShareCode()
            val relativePath = "local-vault/transfers/$id.bin"
            val file = File(appContext.filesDir, relativePath)
            writeAtomically(file, bytes)
            val now = System.currentTimeMillis()
            try {
                dao.upsertTransfer(
                    TransferEntity(
                        id = id,
                        userId = userId,
                        title = title.take(120),
                        fileName = fileName.take(180),
                        transferType = transferType.name,
                        mimeType = mimeType,
                        sizeBytes = bytes.size.toLong(),
                        contentPath = relativePath,
                        entryCount = entryCount.coerceAtLeast(1).toLong(),
                        shareCode = code,
                        sourceRepo = sourceRepo,
                        notes = notes,
                        createdAt = now,
                        updatedAt = now
                    )
                )
            } catch (error: Exception) {
                file.delete()
                throw error
            }
            code
        }
    }

    suspend fun updateLocalTransferContent(
        transferId: String,
        title: String,
        fileName: String,
        bytes: ByteArray,
        entryCount: Int,
        notes: String?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(bytes.size <= MAX_CLOUD_BYTES) { "Dosya boyutu yerel kasa sınırını aşıyor." }
            val existing = requireNotNull(dao.getTransfer(transferId)) { "Yerel kasa kaydı bulunamadı." }
            val relativePath = "local-vault/transfers/$transferId-${UUID.randomUUID()}.bin"
            val newFile = File(appContext.filesDir, relativePath)
            writeAtomically(newFile, bytes)
            try {
                dao.upsertTransfer(
                    existing.copy(
                        title = title.take(120),
                        fileName = fileName.take(180),
                        sizeBytes = bytes.size.toLong(),
                        contentPath = relativePath,
                        entryCount = entryCount.coerceAtLeast(1).toLong(),
                        notes = notes,
                        updatedAt = System.currentTimeMillis()
                    )
                )
                File(appContext.filesDir, existing.contentPath).delete()
            } catch (error: Exception) {
                newFile.delete()
                throw error
            }
        }
    }

    suspend fun deleteTransfer(transferId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val existing = dao.getTransfer(transferId)
            dao.deleteTransfer(transferId)
            existing?.let { File(appContext.filesDir, it.contentPath).delete() }
        }
    }

    suspend fun recordAiFix(
        userId: String,
        repoFullName: String,
        branch: String,
        filePath: String,
        issueSummary: String,
        fixSummary: String,
        severity: FixSeverity,
        appliedToGitHub: Boolean,
        commitSha: String? = null
    ): Result<String> = runCatching {
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        dao.upsertAiFix(
            AiFixEntity(
                id = id,
                userId = userId,
                repoFullName = repoFullName,
                branch = branch,
                filePath = filePath,
                issueSummary = issueSummary,
                fixSummary = fixSummary,
                severity = severity.name,
                appliedToGitHub = appliedToGitHub,
                commitSha = commitSha,
                createdAt = now,
                updatedAt = now
            )
        )
        id
    }

    fun decodeTransferBytes(transfer: LocalTransfer): ByteArray =
        if (transfer.contentBase64.isBlank()) ByteArray(0)
        else Base64.decode(transfer.contentBase64, Base64.DEFAULT)

    private suspend fun createUniqueShareCode(): String {
        repeat(20) {
            val code = "LV" + buildString {
                repeat(6) { append(SHARE_ALPHABET[random.nextInt(SHARE_ALPHABET.length)]) }
            }
            if (dao.countShareCode(code) == 0) return code
        }
        error("Benzersiz yerel paylaşım kodu üretilemedi.")
    }

    private fun writeAtomically(destination: File, bytes: ByteArray) {
        destination.parentFile?.mkdirs()
        val temporary = File(destination.parentFile, destination.name + ".tmp")
        FileOutputStream(temporary).use { output ->
            output.write(bytes)
            output.fd.sync()
        }
        if (!temporary.renameTo(destination)) {
            temporary.delete()
            throw IllegalStateException("Yerel kasa dosyası güvenli biçimde kaydedilemedi.")
        }
    }

    private fun toModel(entity: TransferEntity): LocalTransfer? {
        val file = File(appContext.filesDir, entity.contentPath)
        if (!file.exists()) return null
        val encoded = runCatching { Base64.encodeToString(file.readBytes(), Base64.NO_WRAP) }.getOrNull()
            ?: return null
        return LocalTransfer(
            id = entity.id,
            userId = entity.userId,
            title = entity.title,
            fileName = entity.fileName,
            transferType = entity.transferType,
            mimeType = entity.mimeType,
            sizeBytes = entity.sizeBytes,
            contentBase64 = encoded,
            entryCount = entity.entryCount,
            shareCode = entity.shareCode,
            sourceRepo = entity.sourceRepo,
            notes = entity.notes,
            createdAt = entity.createdAt,
            updatedAt = entity.updatedAt
        )
    }

    companion object {
        const val MAX_CLOUD_BYTES = 650_000
        private const val SHARE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        private val random = SecureRandom()
    }
}
