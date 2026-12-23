package com.projectcitybuild.pcbridge.features.discordbridge

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.localconfig.LocalConfig
import com.projectcitybuild.pcbridge.core.localconfig.LocalConfigKeyValues
import com.projectcitybuild.pcbridge.core.localconfig.default
import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownReason
import com.projectcitybuild.pcbridge.runtime.lifecycle.StartReason
import kotlinx.coroutines.runBlocking
import net.dv8tion.jda.api.JDA
import net.dv8tion.jda.api.JDABuilder
import net.dv8tion.jda.api.entities.Guild
import net.dv8tion.jda.api.entities.SelfMember
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mockStatic
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.time.Duration

class DiscordBridgeLifecycleTest {
    private val discord = FakeDiscordChannel()
    private val jda = mock<JDA>()
    private val service = service()
    private val lifecycle = lifecycle(service)

    private fun service() = DiscordBridgeService(
        localConfig = mock<LocalConfig>().also {
            whenever(it.get()).thenReturn(
                LocalConfigKeyValues.default().copy(
                    discord = LocalConfigKeyValues.Discord(
                        botToken = "test",
                        channels = LocalConfigKeyValues.Discord.Channels(chat = "1"),
                    ),
                ),
            )
        },
    )

    private fun lifecycle(service: DiscordBridgeService) = DiscordBridgeLifecycle(
        plugin = mock(),
        discordBridge = service,
        playerEventListener = DiscordPlayerEventListener(service),
    )

    private suspend fun DiscordBridgeLifecycle.startWithFakeDiscord(reason: StartReason = StartReason.SERVER_START) {
        val guild = mock<Guild>()
        whenever(guild.selfMember).thenReturn(mock<SelfMember>())
        whenever(discord.channel.guild).thenReturn(guild)
        whenever(discord.channel.canTalk()).thenReturn(true)
        whenever(jda.getTextChannelById("1")).thenReturn(discord.channel)
        val builder = mock<JDABuilder>()
        whenever(builder.build()).thenReturn(jda)
        mockStatic(JDABuilder::class.java).use { builders ->
            builders.`when`<JDABuilder> { JDABuilder.createLight(any()) }.thenReturn(builder)
            start(reason)
        }
    }

    @Test
    fun `a server start and stop are announced`() = runBlocking {
        lifecycle.startWithFakeDiscord()
        lifecycle.stop(ShutdownReason.SERVER_STOP)

        assertEquals(listOf(l10n.discord.serverStarted, l10n.discord.serverStopped), discord.messages)
    }

    @Test
    fun `an engine swap is not announced`() = runBlocking {
        lifecycle.startWithFakeDiscord()
        lifecycle.stop(ShutdownReason.ENGINE_SWAP)
        lifecycle(service()).startWithFakeDiscord(StartReason.ENGINE_SWAP)

        assertEquals(listOf(l10n.discord.serverStarted), discord.messages)
    }

    @Test
    fun `a server stop after an engine swap is announced`() = runBlocking {
        lifecycle.startWithFakeDiscord()
        lifecycle.stop(ShutdownReason.ENGINE_SWAP)
        val next = lifecycle(service())
        next.startWithFakeDiscord(StartReason.ENGINE_SWAP)
        next.stop(ShutdownReason.SERVER_STOP)

        assertEquals(listOf(l10n.discord.serverStarted, l10n.discord.serverStopped), discord.messages)
    }

    @Test
    fun `chat from the game is sent before shutdown completes and cannot mention everyone`() = runBlocking {
        lifecycle.startWithFakeDiscord(StartReason.ENGINE_SWAP)

        service.forwardChat(displayName = "Player", message = "hello @everyone")
        lifecycle.stop(ShutdownReason.ENGINE_SWAP)

        val message = discord.messages.single()
        assertTrue("hello" in message)
        assertFalse("@everyone" in message)
    }

    @Test
    fun `a Discord client that does not stop in time is forced to stop`() = runBlocking {
        lifecycle.startWithFakeDiscord()
        whenever(jda.awaitShutdown(any<Duration>())).thenReturn(false)

        lifecycle.stop(ShutdownReason.ENGINE_SWAP)

        verify(jda).shutdownNow()
    }

    @Test
    fun `a Discord client that stops in time sends its last requests`() = runBlocking {
        lifecycle.startWithFakeDiscord()
        whenever(jda.awaitShutdown(any<Duration>())).thenReturn(true)

        lifecycle.stop(ShutdownReason.ENGINE_SWAP)

        verify(jda, never()).shutdownNow()
    }

    @Test
    fun `a Discord failure does not stop the server start`() = runBlocking {
        mockStatic(JDABuilder::class.java).use { builders ->
            builders.`when`<JDABuilder> { JDABuilder.createLight(any()) }.thenThrow(IllegalStateException("bad token"))
            lifecycle.start(StartReason.SERVER_START)
        }

        service.forwardChat(displayName = "Player", message = "hello")
        lifecycle.stop(ShutdownReason.SERVER_STOP)

        assertTrue(discord.messages.isEmpty())
    }
}
