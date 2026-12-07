package com.example.data.repository

import android.util.Base64
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.model.AiFixRecord
import com.example.data.model.CloudTransfer
import com.example.data.model.FixSeverity
import com.example.data.model.TransferType
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.random.Random

class CloudVaultRepository(
    private val db: FirebaseFirestore
) {
    private val auth = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Bulut depolama için Google hesabınızla oturum açmanız gerekir.")
    }

    fun observeTransfers(userId: String): Flow<List<CloudTransfer>> = flow {
        val path = "users/$userId/transfers"
        emitAll(
            db.collection("users").document(userId).collection("transfers")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudTransfer::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeAiFixes(userId: String): Flow<List<AiFixRecord>> = flow {
        val path = "users/$userId/ai_fixes"
        emitAll(
            db.collection("users").document(userId).collection("ai_fixes")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AiFixRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun uploadToCloudVault(
        title: String,
        fileName: String,
        transferType: TransferType,
        mimeType: String,
        bytes: ByteArray,
        entryCount: Int,
        sourceRepo: String? = null,
        notes: String? = null
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/transfers"
        return try {
            val uid = requireUserId()
            if (bytes.size > MAX_CLOUD_BYTES) {
                return Result.failure(
                    IllegalArgumentException(
                        "Dosya boyutu bulut aktarım sınırını (${MAX_CLOUD_BYTES / 1024} KB) aşıyor."
                    )
                )
            }
            val cleanTitle = title.trim().take(120).ifBlank { fileName.take(120).ifBlank { "Aktarım" } }
            val cleanFileName = fileName.trim().take(180).ifBlank { "dosya.bin" }
            val cleanMime = mimeType.trim().take(100).ifBlank { "application/octet-stream" }
            val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
            if (encoded.length > 900_000) {
                return Result.failure(
                    IllegalArgumentException("Kodlanmış veri boyutu 900 KB sınırını aşıyor.")
                )
            }

            val shareCode = generateShareCode()
            val docRef = db.collection("users").document(uid).collection("transfers").document()
            docPath = docRef.path

            val payload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "fileName" to cleanFileName,
                "transferType" to transferType.name,
                "mimeType" to cleanMime,
                "sizeBytes" to bytes.size.toLong(),
                "contentBase64" to encoded,
                "entryCount" to entryCount.coerceIn(1, 5000).toLong(),
                "shareCode" to shareCode,
                "sourceRepo" to sourceRepo?.trim()?.take(140)?.takeIf { it.isNotBlank() },
                "notes" to notes?.trim()?.take(500)?.takeIf { it.isNotBlank() },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            docRef.set(payload).await()
            Result.success(shareCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateCloudTransferContent(
        transferId: String,
        title: String,
        fileName: String,
        bytes: ByteArray,
        entryCount: Int,
        notes: String?
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/transfers/$transferId"
        return try {
            val uid = requireUserId()
            require(transferId.isNotBlank()) { "Aktarım kimliği boş olamaz." }
            if (bytes.size > MAX_CLOUD_BYTES) {
                return Result.failure(
                    IllegalArgumentException("Dosya boyutu ${MAX_CLOUD_BYTES / 1024} KB sınırını aşıyor.")
                )
            }
            val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
            val docRef = db.collection("users").document(uid).collection("transfers").document(transferId)
            docPath = docRef.path

            val updates = mapOf(
                "title" to title.trim().take(120).ifBlank { fileName.take(120) },
                "fileName" to fileName.trim().take(180),
                "sizeBytes" to bytes.size.toLong(),
                "contentBase64" to encoded,
                "entryCount" to entryCount.coerceIn(1, 5000).toLong(),
                "notes" to notes?.trim()?.take(500)?.takeIf { it.isNotBlank() },
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteTransfer(transferId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/transfers/$transferId"
        return try {
            val uid = requireUserId()
            require(transferId.isNotBlank()) { "Aktarım kimliği boş olamaz." }
            val docRef = db.collection("users").document(uid).collection("transfers").document(transferId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordAiFix(
        repoFullName: String,
        branch: String,
        filePath: String,
        issueSummary: String,
        fixSummary: String,
        severity: FixSeverity,
        appliedToGitHub: Boolean,
        commitSha: String? = null
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/ai_fixes"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("ai_fixes").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "repoFullName" to repoFullName.trim().take(140).ifBlank { "yerel-arsiv" },
                "branch" to branch.trim().take(100).ifBlank { "main" },
                "filePath" to filePath.trim().take(300).ifBlank { "dosya" },
                "issueSummary" to issueSummary.trim().take(500).ifBlank { "Kod hatası tespit edildi" },
                "fixSummary" to fixSummary.trim().take(500).ifBlank { "Otomatik onarım uygulandı" },
                "severity" to severity.name,
                "appliedToGitHub" to appliedToGitHub,
                "commitSha" to commitSha?.trim()?.take(64)?.takeIf { it.isNotBlank() },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    fun decodeTransferBytes(transfer: CloudTransfer): ByteArray {
        if (transfer.contentBase64.isBlank()) return ByteArray(0)
        return Base64.decode(transfer.contentBase64, Base64.DEFAULT)
    }

    private fun generateShareCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return buildString {
            append("GV")
            repeat(4) { append(chars[Random.nextInt(chars.length)]) }
        }
    }

    companion object {
        const val MAX_CLOUD_BYTES = 650_000
    }
}
