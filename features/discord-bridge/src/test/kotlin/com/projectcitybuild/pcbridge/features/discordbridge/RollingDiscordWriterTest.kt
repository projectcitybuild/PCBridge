package com.projectcitybuild.pcbridge.features.discordbridge

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import net.dv8tion.jda.api.requests.ErrorResponse
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.time.Duration.Companion.seconds

class RollingDiscordWriterTest {
    private val discord = FakeDiscordChannel()
    private val writer = RollingDiscordWriter(refreshRateMillis = 1)

    @AfterEach
    fun tearDown() = writer.stopImmediately()

    private fun RollingDiscordWriter.flushAndStop() = runBlocking {
        withTimeout(10.seconds) { shutdown() }
    }

    @Test
    fun `shutdown sends all queued lines in order, in messages that Discord accepts`() {
        val codeWriter = RollingDiscordWriter(refreshRateMillis = 1, codeBlocks = true)
        val lines = (1..100).map { "line $it " + "x".repeat(60) }
        lines.forEach(codeWriter::append)

        codeWriter.start(discord.channel)
        codeWriter.flushAndStop()

        assertTrue(discord.messages.size > 1)
        assertTrue(discord.messages.all { it.length <= DISCORD_MESSAGE_LIMIT })
        assertTrue(discord.messages.all { it.startsWith("```\n") && it.endsWith("\n```") })
        assertEquals(
            lines,
            discord.messages.flatMap { it.removeSurrounding("```\n", "\n```").split("\n") },
        )
    }

    @Test
    fun `a text that is too long for one message is split without loss`() {
        // Each symbol has two UTF-16 characters. A split between them corrupts the symbol.
        val text = "a" + "\uD83D\uDE00".repeat(2_500)
        writer.append(text)

        writer.start(discord.channel)
        writer.flushAndStop()

        assertTrue(discord.messages.all { it.length <= DISCORD_MESSAGE_LIMIT })
        assertTrue(discord.messages.none { it.first().isLowSurrogate() || it.last().isHighSurrogate() })
        assertEquals(text, discord.messages.joinToString(""))
    }

    @Test
    fun `later text extends the last message`() {
        writer.start(discord.channel)
        writer.append("first")
        discord.awaitRequest()
        writer.append("second")
        writer.flushAndStop()

        assertEquals(listOf("first\nsecond"), discord.messages)
    }

    @Test
    fun `text is sent again when its message was deleted`() {
        writer.start(discord.channel)
        writer.append("first")
        discord.awaitRequest()
        discord.failures.add(ErrorResponse.UNKNOWN_MESSAGE)
        writer.append("second")
        writer.flushAndStop()

        assertTrue("second" in discord.messages.last())
        assertEquals(2, discord.messages.size)
    }

    @Test
    fun `text that Discord refuses does not stop later text`() {
        discord.failures.add(ErrorResponse.MISSING_PERMISSIONS)
        writer.start(discord.channel)
        writer.append("refused")
        discord.awaitRequest()
        writer.append("later")
        writer.flushAndStop()

        assertEquals(listOf("later"), discord.messages)
    }

    /**
     * No engine is active in a hot reload until the writer stopped.
     */
    @Test
    fun `shutdown does not wait for the refresh interval`() {
        val slowWriter = RollingDiscordWriter(refreshRateMillis = 60_000)
        slowWriter.start(discord.channel)
        slowWriter.append("waiting")

        slowWriter.flushAndStop()

        assertEquals(listOf("waiting"), discord.messages)
    }

    private companion object {
        const val DISCORD_MESSAGE_LIMIT = 2_000
    }
}
