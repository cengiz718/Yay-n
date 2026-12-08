package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.ZipEntryItem
import com.example.data.repository.ZipFileManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ZipFileManagerTest {
    private val manager = ZipFileManager(ApplicationProvider.getApplicationContext<Context>())

    @Test
    fun createsAndExtractsZipArchive() {
        val entries = listOf(
            ZipEntryItem("src/Main.kt", "println(1)".toByteArray(), false),
            ZipEntryItem("README.md", "GitVault".toByteArray(), false)
        )
        val zip = manager.buildZipBytes(entries)
        val extracted = manager.parseZipBytes(zip)
        assertEquals(2, extracted.size)
        assertEquals("GitVault", extracted.first { it.path == "README.md" }.bytes.decodeToString())
        assertEquals("println(1)", extracted.first { it.path == "src/Main.kt" }.bytes.decodeToString())
    }

    @Test
    fun handlesEmptyInputAndRejectsZipSlipPaths() {
        assertTrue(manager.parseZipBytes(ByteArray(0)).isEmpty())
        assertTrue(manager.parseZipBytes(manager.buildZipBytes(emptyList())).isEmpty())

        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            zip.putNextEntry(ZipEntry("../outside.txt"))
            zip.write("unsafe".toByteArray())
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("safe/file.txt"))
            zip.write("safe".toByteArray())
            zip.closeEntry()
        }
        val parsed = manager.parseZipBytes(output.toByteArray())
        assertEquals(1, parsed.size)
        assertEquals("safe/file.txt", parsed.single().path)
    }
}
