package com.example.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "transfers")
data class TransferEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val title: String,
    val fileName: String,
    val transferType: String,
    val mimeType: String,
    val sizeBytes: Long,
    val contentPath: String,
    val entryCount: Long,
    val shareCode: String,
    val sourceRepo: String?,
    val notes: String?,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(tableName = "ai_fixes")
data class AiFixEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val repoFullName: String,
    val branch: String,
    val filePath: String,
    val issueSummary: String,
    val fixSummary: String,
    val severity: String,
    val appliedToGitHub: Boolean,
    val commitSha: String?,
    val createdAt: Long,
    val updatedAt: Long
)

@Dao
interface LocalVaultDao {
    @Query("SELECT * FROM transfers WHERE userId = :userId ORDER BY createdAt DESC")
    fun observeTransfers(userId: String): Flow<List<TransferEntity>>

    @Query("SELECT * FROM ai_fixes WHERE userId = :userId ORDER BY createdAt DESC")
    fun observeAiFixes(userId: String): Flow<List<AiFixEntity>>

    @Query("SELECT * FROM transfers WHERE id = :id LIMIT 1")
    suspend fun getTransfer(id: String): TransferEntity?

    @Query("SELECT COUNT(*) FROM transfers WHERE shareCode = :shareCode")
    suspend fun countShareCode(shareCode: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTransfer(entity: TransferEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAiFix(entity: AiFixEntity)

    @Query("DELETE FROM transfers WHERE id = :id")
    suspend fun deleteTransfer(id: String)
}

@Database(
    entities = [TransferEntity::class, AiFixEntity::class],
    version = 1,
    exportSchema = false
)
abstract class LocalVaultDatabase : RoomDatabase() {
    abstract fun localVaultDao(): LocalVaultDao
}
