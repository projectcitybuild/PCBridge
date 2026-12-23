package com.projectcitybuild.pcbridge.features.discordbridge

import org.apache.logging.log4j.core.LogEvent
import org.apache.logging.log4j.core.Logger
import org.apache.logging.log4j.core.appender.AbstractAppender
import org.apache.logging.log4j.core.config.Property
import java.io.PrintWriter
import java.io.StringWriter
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.atomic.AtomicBoolean

internal class DiscordConsoleAppender(
    private val writer: RollingDiscordWriter,
    levels: Set<String>,
) : AbstractAppender("PCBridgeDiscordConsole", null, null, true, emptyArray<Property>()) {
    private val enabledLevels = levels.map(String::lowercase).toSet()
    private val acceptingEvents = AtomicBoolean(true)

    override fun append(event: LogEvent) {
        if (!acceptingEvents.get() || event.level.name().lowercase() !in enabledLevels) return
        val loggerName = event.loggerName.orEmpty()
        if (isBridgeLogger(loggerName)) return

        val message = buildString {
            append(
                "${TIME_FORMAT.format(Instant.ofEpochMilli(event.timeMillis).atZone(ZoneId.systemDefault()))} " +
                    "${event.level.name()} [$loggerName]: ",
            )
            append(event.message?.formattedMessage.orEmpty())
            event.thrown?.let { throwable ->
                val stackTrace = StringWriter()
                throwable.printStackTrace(PrintWriter(stackTrace))
                append('\n')
                append(stackTrace)
            }
        }

        if (message.isBlank()) return

        writer.append(
            message
                .replace("```", "`\u200B``")
                .replace("\r\n", "\n")
                .replace("\r", "\n"),
        )
    }

    fun detachFromRootLogger() {
        acceptingEvents.set(false)
        val root = org.apache.logging.log4j.LogManager
            .getRootLogger() as? Logger ?: return
        root.removeAppender(this)
        stop()
    }

    private fun isBridgeLogger(name: String): Boolean = name.startsWith("net.dv8tion.") ||
        name.startsWith("okhttp3.") ||
        name.startsWith("com.projectcitybuild.pcbridge.features.discordbridge.")

    private companion object {
        val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")
    }
}
