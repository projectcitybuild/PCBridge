package com.projectcitybuild.pcbridge.runtime.discord

import com.projectcitybuild.pcbridge.core.localconfig.LocalConfig
import com.projectcitybuild.pcbridge.core.localconfig.LocalConfigBacking
import com.projectcitybuild.pcbridge.core.localconfig.LocalConfigKeyValues
import com.projectcitybuild.pcbridge.core.localconfig.default
import com.projectcitybuild.pcbridge.core.observability.errors.ErrorTracker
import com.projectcitybuild.pcbridge.core.pcbridgeapi.discord.models.DiscordEmbed
import com.projectcitybuild.pcbridge.core.pcbridgeapi.discord.services.DiscordHttpService
import com.projectcitybuild.pcbridge.runtime.scheduling.PeriodicRunner
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.io.File
import java.io.IOException
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class DiscordSendTest {
    private val webhookUrl = "https://discord.example.test/webhook"
    private val service = mock<DiscordHttpService>()
    private val requests = Channel<List<DiscordEmbed>>(Channel.UNLIMITED)

    @Test
    fun `sends every embed in order and at most ten per request`() = runTestWithTimeout {
        val allQueued = CompletableDeferred<Unit>()
        onRequest { embeds ->
            allQueued.await()
            requests.send(embeds)
        }
        val sender = sender(PeriodicRunner(1.milliseconds))
        val embeds = embeds(12)

        // The first request waits, so that the other embeds collect in the queue
        sender.send(embeds.first())
        embeds.drop(1).forEach(sender::send)
        allQueued.complete(Unit)

        val delivered = mutableListOf<List<DiscordEmbed>>()
        while (delivered.flatten().size < embeds.size) delivered += requests.receive()
        assertEquals(embeds, delivered.flatten())
        assertTrue(delivered.all { it.size <= 10 }, "Discord rejects more than 10 embeds")
        sender.shutdown()
    }

    @Test
    fun `sends an embed again after a failed request`() = runTestWithTimeout {
        var attempts = 0
        onRequest { embeds ->
            if (++attempts == 1) throw IOException("Discord is unavailable")
            requests.send(embeds)
        }
        val sender = sender(PeriodicRunner(1.milliseconds))
        val embeds = embeds(1)

        embeds.forEach(sender::send)

        assertEquals(embeds, requests.receive())
        sender.shutdown()
    }

    @Test
    fun `shutdown delivers queued embeds and then accepts no more`() = runTestWithTimeout {
        onRequest(requests::send)
        // With this interval, only shutdown can send what remains after the first request
        val sender = sender(PeriodicRunner(1.hours))
        val embeds = embeds(15)

        embeds.forEach(sender::send)
        sender.shutdown()
        sender.send(DiscordEmbed(title = "too late"))
        requests.close()

        val delivered = mutableListOf<DiscordEmbed>()
        for (request in requests) delivered += request
        assertEquals(embeds, delivered)
    }

    @Test
    fun `shutdown delivers a large queue although one request fails`() = runTestWithTimeout {
        var attempts = 0
        onRequest { embeds ->
            if (++attempts == 3) throw IOException("Discord is unavailable")
            requests.send(embeds)
        }
        val sender = sender(PeriodicRunner(1.hours))
        val embeds = embeds(65)

        embeds.forEach(sender::send)
        sender.shutdown()
        requests.close()

        val delivered = mutableListOf<DiscordEmbed>()
        for (request in requests) delivered += request
        assertEquals(embeds, delivered)
    }

    @Test
    fun `sends nothing when no webhook is configured`() = runTestWithTimeout {
        val sender = sender(PeriodicRunner(1.milliseconds), webhookUrl = "")

        sender.send(DiscordEmbed(title = "ignored"))
        sender.shutdown()

        verify(service, never()).executeWebhook(any(), any())
    }

    private suspend fun onRequest(handle: suspend (List<DiscordEmbed>) -> Unit) {
        whenever(service.executeWebhook(any(), any())).doSuspendableAnswer { invocation ->
            assertEquals(webhookUrl, invocation.getArgument(0))
            handle(invocation.getArgument(1))
        }
    }

    private fun embeds(count: Int) = (1..count).map { DiscordEmbed(title = "Embed $it") }

    private fun sender(
        runner: PeriodicRunner,
        webhookUrl: String = this.webhookUrl,
    ): DiscordSend {
        val values = LocalConfigKeyValues.default().copy(
            discord = LocalConfigKeyValues.Discord(webhookUrl),
        )
        val localConfig = LocalConfig(
            file = File("unused.json"),
            fileStorage = object : LocalConfigBacking<LocalConfigKeyValues> {
                override fun readSync(file: File) = values
            },
        )
        return DiscordSend(localConfig, service, ErrorTracker(mock()), runner)
    }

    private fun runTestWithTimeout(block: suspend () -> Unit) = runBlocking {
        withTimeout(10.seconds) { block() }
    }
}
