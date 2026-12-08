package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.TransferType
import com.example.data.repository.LocalVaultRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LocalVaultRepositoryTest {
    private lateinit var repository: LocalVaultRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.deleteDatabase("gitvault_local_vault.db")
        repository = LocalVaultRepository(context)
    }

    @Test
    fun insertUpdateDeleteAndListTransfers() = runBlocking {
        val code = repository.uploadToLocalVault(
            userId = "test-user",
            title = "İlk kayıt",
            fileName = "note.txt",
            transferType = TransferType.SINGLE_FILE,
            mimeType = "text/plain",
            bytes = "ilk".toByteArray(),
            entryCount = 1
        ).getOrThrow()

        val inserted = repository.observeTransfers("test-user").first().single()
        assertEquals("İlk kayıt", inserted.title)
        assertEquals("ilk", repository.decodeTransferBytes(inserted).decodeToString())

        repository.updateLocalTransferContent(
            transferId = inserted.id,
            title = "Güncel kayıt",
            fileName = "updated.txt",
            bytes = "güncel".toByteArray(),
            entryCount = 2,
            notes = "test"
        ).getOrThrow()

        val updated = repository.observeTransfers("test-user").first().single()
        assertEquals("Güncel kayıt", updated.title)
        assertEquals("güncel", repository.decodeTransferBytes(updated).decodeToString())
        assertEquals(code, updated.shareCode)

        repository.deleteTransfer(inserted.id).getOrThrow()
        assertTrue(repository.observeTransfers("test-user").first().isEmpty())
    }

    @Test
    fun shareCodesAreUniqueAndSizeLimitIsEnforced() = runBlocking {
        val codes = (1..20).map {
            repository.uploadToLocalVault(
                userId = "test-user",
                title = "Kayıt $it",
                fileName = "$it.txt",
                transferType = TransferType.SINGLE_FILE,
                mimeType = "text/plain",
                bytes = byteArrayOf(it.toByte()),
                entryCount = 1
            ).getOrThrow()
        }
        assertEquals(codes.size, codes.toSet().size)
        assertNotEquals("", codes.first())

        val tooLarge = repository.uploadToLocalVault(
            userId = "test-user",
            title = "Büyük",
            fileName = "large.bin",
            transferType = TransferType.SINGLE_FILE,
            mimeType = "application/octet-stream",
            bytes = ByteArray(LocalVaultRepository.MAX_CLOUD_BYTES + 1),
            entryCount = 1
        )
        assertFalse(tooLarge.isSuccess)
        assertEquals(20, repository.observeTransfers("test-user").first().size)
    }
}
