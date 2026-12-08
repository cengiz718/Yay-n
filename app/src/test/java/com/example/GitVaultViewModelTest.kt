package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.core.TokenPreferences
import com.example.data.repository.AiProgramStudioRepository
import com.example.data.repository.AiRepoFixerRepository
import com.example.data.repository.GitHubRepository
import com.example.data.repository.LocalVaultRepository
import com.example.data.repository.ZipFileManager
import com.example.ui.GitVaultViewModel
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GitVaultViewModelTest {
    @Test
    fun searchQueryUpdateChangesUiState() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val viewModel = GitVaultViewModel(
            currentUserId = "local-device",
            tokenPreferences = TokenPreferences(context),
            gitHubRepository = GitHubRepository(),
            zipFileManager = ZipFileManager(context),
            localVaultRepository = LocalVaultRepository(context),
            aiRepoFixerRepository = AiRepoFixerRepository(),
            aiProgramStudioRepository = AiProgramStudioRepository()
        )

        viewModel.updateSearchQuery("android")
        assertEquals("android", viewModel.uiState.value.repoSearchQuery)
    }
}
