package com.example

import com.example.data.repository.GitHubRepository
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubRepositoryTest {
    @Test
    fun addsAuthorizationHeaderWhenTokenIsPresent() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setBody("""{"login":"tester"}"""))
        server.start()
        try {
            val repository = GitHubRepository(server.url("/").toString())
            val result = repository.fetchUserProfile("me", "test-token-not-real")
            assertTrue(result.isSuccess)
            assertEquals("Bearer test-token-not-real", server.takeRequest().getHeader("Authorization"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun omitsAuthorizationHeaderWhenTokenIsBlank() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setBody("""{"login":"public-user"}"""))
        server.start()
        try {
            val repository = GitHubRepository(server.url("/").toString())
            val result = repository.fetchUserProfile("public-user", "   ")
            assertTrue(result.isSuccess)
            assertNull(server.takeRequest().getHeader("Authorization"))
        } finally {
            server.shutdown()
        }
    }
}
