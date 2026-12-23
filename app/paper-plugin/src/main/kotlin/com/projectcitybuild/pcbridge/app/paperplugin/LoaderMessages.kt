package com.projectcitybuild.pcbridge.app.paperplugin

import com.projectcitybuild.pcbridge.app.paperplugin.commands.CommandFingerprintDiff
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.MiniMessage
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import kotlin.time.Duration
import kotlin.time.DurationUnit

/**
 * Messages of the loader plugin.
 *
 * These messages are not in core/l10n, because the loader must not contain
 * engine modules: the engine class loader asks the loader first, thus a copy
 * in the loader would replace the copy in each new engine.
 */
internal object LoaderMessages {
    private val miniMessage = MiniMessage.miniMessage()

    private const val MAX_DIFF_LINES = 10

    fun engineUnavailable(): Component = miniMessage.deserialize(
        "<#FFD166>PCBridge is reloading. Try again in a moment.",
    )

    fun connectionsPaused(): Component = miniMessage.deserialize(
        "<#FFD166>The server is updating. Try again in a moment.",
    )

    fun hotReloadStarted(): Component = miniMessage.deserialize(
        "<#FFD166>Hot reload started. Loading the newest engine...",
    )

    fun hotReloadInProgress(): Component = miniMessage.deserialize(
        "<#FFD166>A hot reload is already in progress.",
    )

    fun hotReloadSwapped(
        label: String,
        interruption: Duration,
    ): Component = miniMessage.deserialize(
        "<#6BFF95>Hot reload complete. Engine <#64D8FF><label></#64D8FF> is now active. " +
            "Interruption: <#64D8FF><interruption></#64D8FF>.",
        Placeholder.unparsed("label", label),
        Placeholder.unparsed("interruption", interruption.toString(DurationUnit.SECONDS, decimals = 2)),
    )

    fun hotReloadOldEngineStopFailed(reason: String): Component = miniMessage.deserialize(
        "<#FFD166>The old engine did not stop cleanly: <#64D8FF><reason></#64D8FF>. Check the server log.",
        Placeholder.unparsed("reason", reason),
    )

    fun hotReloadLeakedEngines(count: Int): Component = miniMessage.deserialize(
        "<#FFD166>Old engines that the garbage collection did not remove: <#64D8FF><count></#64D8FF>. " +
            "If this number increases with each hot reload, restart the server when possible.",
        Placeholder.unparsed("count", count.toString()),
    )

    fun hotReloadCommandsChanged(
        label: String,
        diff: CommandFingerprintDiff,
    ): Component {
        val lines = diff.removed.map { "- $it" } + diff.added.map { "+ $it" }
        var message = miniMessage.deserialize(
            "<#FF6B6B>Hot reload cancelled. The commands of engine <#64D8FF><label></#64D8FF> are different. " +
                "Restart the server to deploy this engine. The current engine is still active.",
            Placeholder.unparsed("label", label),
        )
        lines.take(MAX_DIFF_LINES).forEach { line ->
            message = message.appendNewline().append(
                miniMessage.deserialize(
                    "<#B0B8C4><line>",
                    Placeholder.unparsed("line", line),
                ),
            )
        }
        if (lines.size > MAX_DIFF_LINES) {
            message = message.appendNewline().append(
                miniMessage.deserialize(
                    "<#B0B8C4>...and <#64D8FF><count></#64D8FF> more. Check the server log.",
                    Placeholder.unparsed("count", (lines.size - MAX_DIFF_LINES).toString()),
                ),
            )
        }
        return message
    }

    fun hotReloadLoadFailed(reason: String): Component = miniMessage.deserialize(
        "<#FF6B6B>Hot reload failed: <#64D8FF><reason></#64D8FF>. The current engine is still active.",
        Placeholder.unparsed("reason", reason),
    )

    fun hotReloadRolledBack(
        label: String,
        reason: String,
    ): Component = miniMessage.deserialize(
        "<#FFD166>The new engine did not start: <#64D8FF><reason></#64D8FF>. " +
            "Engine <#64D8FF><label></#64D8FF> is active again.",
        Placeholder.unparsed("reason", reason),
        Placeholder.unparsed("label", label),
    )

    fun hotReloadNoEngineActive(reason: String): Component = miniMessage.deserialize(
        "<#FF6B6B>The new engine did not start: <#64D8FF><reason></#64D8FF>. " +
            "No engine is active. Fix the engine and hot reload again, or restart the server.",
        Placeholder.unparsed("reason", reason),
    )

    fun hotReloadUnexpectedFailure(reason: String): Component = miniMessage.deserialize(
        "<#FF6B6B>Hot reload failed: <#64D8FF><reason></#64D8FF>. Check the server log.",
        Placeholder.unparsed("reason", reason),
    )
}

/**
 * A short reason for a failure, for a message to an operator.
 */
internal fun Throwable.reason(): String = message?.takeIf { it.isNotBlank() } ?: javaClass.simpleName
