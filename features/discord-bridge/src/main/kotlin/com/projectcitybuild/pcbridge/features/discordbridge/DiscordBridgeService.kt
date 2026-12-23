package com.projectcitybuild.pcbridge.features.discordbridge

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.localconfig.LocalConfig
import com.projectcitybuild.pcbridge.core.observability.logging.logSync
import com.projectcitybuild.pcbridge.runtime.chat.ChatForwarder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import net.dv8tion.jda.api.EmbedBuilder
import net.dv8tion.jda.api.JDA
import net.dv8tion.jda.api.JDABuilder
import net.dv8tion.jda.api.Permission
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.apache.logging.log4j.LogManager
import org.apache.logging.log4j.core.Logger
import java.awt.Color
import java.util.UUID
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaDuration

/**
 * Forwards the chat, the player events and the console to Discord.
 *
 * Call [start], and then [connect]. The connection can be slow, thus text that
 * the server forwards before the connection is ready is sent later.
 */
class DiscordBridgeService(
    private val localConfig: LocalConfig,
    private val createClient: (botToken: String) -> JDA = { JDABuilder.createLight(it).build() },
) : ChatForwarder {
    @Volatile
    private var stopped = false

    /**
     * False when the bot cannot send player events in the chat channel.
     */
    @Volatile
    private var playerEventsEnabled = true

    @Volatile
    private var chatWriter: RollingDiscordWriter? = null
    private var jda: JDA? = null
    private var chatChannel: TextChannel? = null
    private var areWritersStarted = false
    private var consoleWriter: RollingDiscordWriter? = null
    private var consoleAppender: DiscordConsoleAppender? = null
    private var serverStarted = false

    /**
     * Starts to collect the text for Discord.
     *
     * @param previous What the previous engine did not send.
     * @return false if the server has no Discord bot. Do not call [connect] then.
     */
    internal fun start(previous: UnsentDiscordText? = null): Boolean {
        val config = localConfig.get().discord
        logSync.info {
            "Starting native Discord bridge " +
                "(chat channel configured=${config.channels.chat.isNotBlank()}, " +
                "console channel configured=${config.channels.console.isNotBlank()})"
        }
        if (config.botToken.isBlank()) {
            logSync.warn { "Discord bot token is not configured; native Discord forwarding is disabled" }
            return false
        }
        if (config.channels.chat.isNotBlank()) {
            chatWriter = RollingDiscordWriter(CHAT_FLUSH_INTERVAL_MILLIS).also { previous?.chat?.forEach(it::append) }
        }
        if (config.channels.console.isNotBlank()) {
            val writer = RollingDiscordWriter(
                refreshRateMillis = consoleRefreshRateMillis(config.console.refreshRateSeconds),
                codeBlocks = true,
            )
            consoleWriter = writer
            previous?.console?.forEach(writer::append)
            attachConsoleAppender(writer, config.console.levels)
        }
        return true
    }

    /**
     * Connects to Discord. A failure disables the forwarding, but does not throw.
     *
     * If the caller is cancelled, call [shutdown] to stop the client.
     *
     * @param onConnected Runs before the writers send the collected text.
     */
    suspend fun connect(onConnected: suspend () -> Unit) {
        val config = localConfig.get().discord
        var startupStage = "creating the JDA client"
        try {
            val client = createClient(config.botToken)
            jda = client
            startupStage = "waiting for JDA readiness"
            // awaitReady() blocks its thread, thus only an interrupt stops it.
            withTimeout(CONNECTION_TIMEOUT) { runInterruptible { client.awaitReady() } }
            logSync.info { "PCBridge Discord bot is connected and ready" }

            startupStage = "resolving Discord channels"
            val chatChannel = resolveChannel(client, config.channels.chat, "chat")
            val consoleChannel = resolveChannel(client, config.channels.console, "console")
            this.chatChannel = chatChannel
            onConnected()

            startupStage = "starting Discord forwarding"
            areWritersStarted = true
            startChat(chatChannel)
            startConsole(consoleChannel)
        } catch (failure: TimeoutCancellationException) {
            logSync.warn { "Discord bot did not become ready within $CONNECTION_TIMEOUT; Discord forwarding is disabled" }
            shutdown()
        } catch (failure: CancellationException) {
            throw failure
        } catch (failure: Exception) {
            logSync.error {
                "Could not start the PCBridge Discord bot during $startupStage " +
                    "(${failure.javaClass.simpleName}); Discord forwarding is disabled"
            }
            shutdown()
        }
    }

    private fun startChat(channel: TextChannel?) {
        val writer = chatWriter ?: return
        if (channel == null) {
            chatWriter = null
            writer.stopImmediately()
            return
        }
        playerEventsEnabled = channel.guild.selfMember.hasPermission(channel, Permission.MESSAGE_EMBED_LINKS)
        writer.start(channel, acceptsEmbeds = playerEventsEnabled)
        logSync.info { "Discord chat forwarding is active" }
        if (playerEventsEnabled) {
            logSync.info { "Discord player event forwarding is active" }
        } else {
            logSync.warn { "Discord bot is missing Embed Links permission in the chat channel; player events are disabled" }
        }
    }

    private fun startConsole(channel: TextChannel?) {
        val writer = consoleWriter ?: return
        if (channel == null) {
            consoleAppender?.detachFromRootLogger()
            consoleAppender = null
            consoleWriter = null
            writer.stopImmediately()
            return
        }
        writer.start(channel)
        logSync.info { "Discord console forwarding is active" }
    }

    suspend fun announceStarted() {
        val channel = chatChannel ?: return
        if (stopped || serverStarted) return

        sendLifecycleMessage(channel, l10n.discord.serverStarted)
        serverStarted = true
    }

    /**
     * Continues after a previous engine that announced the server start. Thus,
     * this engine must announce the server stop.
     */
    fun continueStarted() {
        if (stopped || chatChannel == null) return
        serverStarted = true
    }

    suspend fun announceStopped() {
        if (!serverStarted) return
        serverStarted = false
        chatChannel?.let { sendLifecycleMessage(it, l10n.discord.serverStopped) }
    }

    override fun forwardChat(
        displayName: String,
        message: String,
    ) {
        val content = PlainTextComponentSerializer
            .plainText()
            .serialize(l10n.discord.chatMessage(displayName, message))
            .suppressMentions()
        chatWriter?.append(content)
    }

    fun forwardJoin(
        username: String,
        uuid: UUID,
    ) = forwardPlayerEvent(username, uuid, joined = true)

    fun forwardQuit(
        username: String,
        uuid: UUID,
    ) = forwardPlayerEvent(username, uuid, joined = false)

    private fun forwardPlayerEvent(
        username: String,
        uuid: UUID,
        joined: Boolean,
    ) {
        if (!playerEventsEnabled) return
        val eventMessage = if (joined) l10n.discord.playerJoined(username) else l10n.discord.playerLeft(username)
        val description =
            PlainTextComponentSerializer
                .plainText()
                .serialize(eventMessage)
                .suppressMentions()
                .take(MAX_EMBED_DESCRIPTION_LENGTH)
        val color = if (joined) l10n.discord.playerJoinColor else l10n.discord.playerLeaveColor
        val avatar = AVATAR_URL.format(uuid.toString().replace("-", ""))
        val embed =
            EmbedBuilder()
                .setDescription(description)
                .setColor(Color(color.coerceIn(0, MAX_COLOR)))
                .setAuthor(username.take(MAX_AUTHOR_LENGTH), null, avatar)
                .build()
        chatWriter?.append(embed)
    }

    /**
     * Stops the collection of text before the connection is ready. Call
     * [shutdown] after this.
     *
     * @param isStartAnnounced Tells if an earlier engine announced the start.
     * @return the text that is not sent, or null if the writers send it, or if
     * the forwarding is disabled.
     */
    internal fun takeUnsent(isStartAnnounced: Boolean): UnsentDiscordText? {
        if (stopped || areWritersStarted) return null
        val chat = chatWriter
        val console = consoleWriter
        chatWriter = null
        consoleWriter = null
        consoleAppender?.detachFromRootLogger()
        consoleAppender = null
        if (chat == null && console == null) return null
        return UnsentDiscordText(
            isStartAnnounced = isStartAnnounced || serverStarted,
            chat = chat?.takeUnsent().orEmpty(),
            console = console?.takeUnsent().orEmpty(),
        )
    }

    suspend fun shutdown() {
        if (stopped) return
        stopped = true

        consoleAppender?.detachFromRootLogger()
        consoleAppender = null

        try {
            withContext(NonCancellable) {
                listOfNotNull(chatWriter, consoleWriter).forEach { writer -> launch { flush(writer) } }
            }
        } finally {
            chatChannel = null
            chatWriter = null
            consoleWriter = null
            jda?.let { disconnect(it) }
            jda = null
        }
    }

    private suspend fun flush(writer: RollingDiscordWriter) {
        try {
            withTimeout(WRITER_SHUTDOWN_TIMEOUT_SECONDS.seconds) { writer.shutdown() }
        } catch (failure: Throwable) {
            writer.stopImmediately()
            logSync.error {
                "Failed to flush a PCBridge Discord message writer (${failure.javaClass.simpleName})"
            }
        }
    }

    /**
     * Stops [client] and waits for its threads. In a hot reload, a thread that
     * continues uses classes of an engine that the loader unloaded.
     */
    private suspend fun disconnect(client: JDA) = withContext(NonCancellable + Dispatchers.IO) {
        client.shutdown()
        if (!client.awaitShutdown(CLIENT_SHUTDOWN_TIMEOUT.toJavaDuration())) {
            logSync.warn { "The Discord client did not stop in $CLIENT_SHUTDOWN_TIMEOUT. Stopping it immediately." }
            client.shutdownNow()
            client.awaitShutdown(CLIENT_FORCED_SHUTDOWN_TIMEOUT.toJavaDuration())
        }
    }

    private suspend fun sendLifecycleMessage(
        channel: TextChannel,
        message: String,
    ) {
        try {
            withTimeout(LIFECYCLE_MESSAGE_TIMEOUT_SECONDS.seconds) {
                channel.sendMessage(message).await()
            }
        } catch (failure: CancellationException) {
            if (failure !is TimeoutCancellationException) throw failure
            logSync.warn { "Timed out sending a PCBridge Discord lifecycle message" }
        } catch (failure: Exception) {
            logSync.error {
                "Could not send a PCBridge Discord lifecycle message (${failure.javaClass.simpleName})"
            }
        }
    }

    private fun resolveChannel(
        client: JDA,
        channelId: String,
        purpose: String,
    ): TextChannel? {
        if (channelId.isBlank()) {
            logSync.warn { "Discord $purpose channel ID is not configured; that destination is disabled" }
            return null
        }
        if (channelId.toLongOrNull()?.let { it > 0L } != true) {
            logSync.warn { "Discord $purpose channel ID is invalid; that destination is disabled" }
            return null
        }
        val channel =
            try {
                client.getTextChannelById(channelId)
            } catch (failure: Exception) {
                logSync.warn { "Discord $purpose channel could not be resolved (${failure.javaClass.simpleName})" }
                null
            }
        if (channel == null) {
            logSync.warn { "Discord $purpose channel '$channelId' was not found or is not a text channel" }
            return null
        }
        if (!channel.canTalk()) {
            logSync.warn { "Discord bot cannot send messages in the $purpose channel '$channelId'" }
            return null
        }
        return channel
    }

    private fun attachConsoleAppender(
        writer: RollingDiscordWriter,
        levels: List<String>,
    ) {
        val supportedLevels = setOf("trace", "debug", "info", "warn", "error", "fatal")
        val normalizedLevels = levels.map(String::lowercase).toSet()
        val invalidLevels = normalizedLevels - supportedLevels
        if (invalidLevels.isNotEmpty()) {
            logSync.warn { "Ignoring unsupported Discord console levels: ${invalidLevels.sorted().joinToString()}" }
        }
        val appender = DiscordConsoleAppender(writer, normalizedLevels.intersect(supportedLevels))
        appender.start()
        val root = LogManager.getRootLogger() as? Logger
        if (root == null) {
            appender.stop()
            logSync.warn { "Log4j root logger is unavailable; Discord console forwarding is disabled" }
            return
        }
        root.addAppender(appender)
        consoleAppender = appender
    }

    private fun consoleRefreshRateMillis(seconds: Double): Long {
        if (!seconds.isFinite() || seconds <= 0.0) {
            logSync.warn { "Invalid Discord console refresh rate; using 1.5 seconds" }
            return CHAT_FLUSH_INTERVAL_MILLIS
        }
        return (seconds * 1_000).toLong().coerceAtLeast(1L)
    }

    private fun String.suppressMentions() = replace("@", "@\u200B")

    private companion object {
        val CONNECTION_TIMEOUT = 30.seconds
        const val LIFECYCLE_MESSAGE_TIMEOUT_SECONDS = 5L
        const val WRITER_SHUTDOWN_TIMEOUT_SECONDS = 5L
        val CLIENT_SHUTDOWN_TIMEOUT = 3.seconds
        val CLIENT_FORCED_SHUTDOWN_TIMEOUT = 1.seconds
        const val CHAT_FLUSH_INTERVAL_MILLIS = 1_500L
        const val MAX_AUTHOR_LENGTH = 256
        const val MAX_EMBED_DESCRIPTION_LENGTH = 3_900
        const val MAX_COLOR = 0xFFFFFF
        const val AVATAR_URL = "https://minotar.net/helm/%s/64.png"
    }
}
