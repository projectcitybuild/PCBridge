package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb

import io.opentelemetry.api.OpenTelemetry
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.UUID

class PCBHttpTest {
    /**
     * An idle thread stays for one minute, and an idle connection for five. In
     * a hot reload, they keep the old engine in memory.
     */
    @Test
    fun `close stops the request threads`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(200).setBody("{}"))
            server.start()
            val otherThreads = dispatcherThreads()
            val http = PCBHttp(
                authToken = "test-token",
                baseURL = server.url("/").toString(),
                logger = null,
                openTelemetry = OpenTelemetry.noop(),
            )
            http.connection.start(UUID.randomUUID())
            val threads = dispatcherThreads() - otherThreads
            assertTrue(threads.isNotEmpty())

            http.close()

            threads.forEach { it.join(5_000) }
            assertFalse(threads.any { it.isAlive })
        }
    }

    private fun dispatcherThreads(): Set<Thread> = Thread
        .getAllStackTraces()
        .keys
        .filter { it.name.startsWith("OkHttp") && "TaskRunner" !in it.name }
        .toSet()
}
