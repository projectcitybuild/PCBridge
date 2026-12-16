package com.projectcitybuild.pcbridge.features.outbox.hooks.commands

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.outbox.services.ReliableEventOutbox
import com.projectcitybuild.pcbridge.core.support.java.toUuidOrNull
import com.projectcitybuild.pcbridge.features.outbox.OutboxPermissions
import com.projectcitybuild.pcbridge.features.outbox.outboxTracer
import com.projectcitybuild.pcbridge.platform.paper.commands.BrigadierCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.CommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.paper.commands.PaperCommandContext
import com.projectcitybuild.pcbridge.platform.paper.commands.PluginCommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.paper.commands.arguments.Argument
import com.projectcitybuild.pcbridge.platform.paper.commands.command
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.executesSuspending
import com.projectcitybuild.pcbridge.runtime.commands.runCommandTracedSafely
import org.bukkit.plugin.Plugin
import java.util.UUID

class OutboxCommand(
    private val plugin: Plugin,
    private val outbox: ReliableEventOutbox,
    private val taskExecutor: CommandTaskExecutor = PluginCommandTaskExecutor(plugin),
) : BrigadierCommand {
    private val targetArg = Argument.string("target")

    override val builder = command("outbox") {
        description = "Views, retries and clears failed outbox events"
        requiresPermission(OutboxPermissions.MANAGE)

        literal("list") {
            executesSuspending(taskExecutor, ::list)
        }
        literal("retry") {
            argument(targetArg) {
                executesSuspending(taskExecutor, ::retry)
            }
        }
        literal("clear") {
            argument(targetArg) {
                executesSuspending(taskExecutor, ::clear)
            }
        }
    }

    private suspend fun list(context: PaperCommandContext) = context.runCommandTracedSafely(outboxTracer) {
        val sender = context.source.sender
        val events = outbox.listFailed(LIST_LIMIT)

        if (events.isEmpty()) {
            sender.sendMessage(l10n.outbox.failedEventsEmpty)
            return@runCommandTracedSafely
        }

        sender.sendMessage(l10n.outbox.failedEventsHeader(LIST_LIMIT))

        events.forEach { event ->
            sender.sendMessage(
                l10n.outbox.failedEventEntry(
                    id = event.id.toString(),
                    eventType = event.eventType,
                    attempts = event.attempts,
                    error = event.lastError,
                ),
            )
        }
    }

    private suspend fun retry(context: PaperCommandContext) = context.runCommandTracedSafely(outboxTracer) {
        val sender = context.source.sender
        val target = targetArg.get(context)

        if (target.equals(ALL, ignoreCase = true)) {
            val requeued = processAllFailed { outbox.replayFailed(it) }
            sender.sendMessage(l10n.outbox.eventsRequeued(requeued))
            return@runCommandTracedSafely
        }

        val eventId = target.toUuidOrNull()
        if (eventId == null) {
            sender.sendMessage(l10n.outbox.errorInvalidEventId)
            return@runCommandTracedSafely
        }

        if (outbox.replayFailed(eventId)) {
            sender.sendMessage(l10n.outbox.eventsRequeued(1))
        } else {
            sender.sendMessage(l10n.outbox.errorEventNotFailed)
        }
    }

    private suspend fun clear(context: PaperCommandContext) = context.runCommandTracedSafely(outboxTracer) {
        val sender = context.source.sender
        val target = targetArg.get(context)

        if (target.equals(ALL, ignoreCase = true)) {
            val requeued = processAllFailed { outbox.deleteFailed(it) }
            sender.sendMessage(l10n.outbox.eventsCleared(requeued))
            return@runCommandTracedSafely
        }

        val eventId = target.toUuidOrNull()
        if (eventId == null) {
            sender.sendMessage(l10n.outbox.errorInvalidEventId)
            return@runCommandTracedSafely
        }

        if (outbox.deleteFailed(eventId)) {
            sender.sendMessage(l10n.outbox.eventsCleared(1))
        } else {
            sender.sendMessage(l10n.outbox.errorEventNotFailed)
        }
    }

    /**
     * Applies [action] to every failed event in batches. Stops when a pass makes no changes,
     * which prevents an endless loop if an action cannot move an event out of FAILED.
     */
    private suspend fun processAllFailed(action: suspend (UUID) -> Boolean): Int {
        var total = 0
        while (true) {
            val batch = outbox.listFailed(BATCH_SIZE)
            if (batch.isEmpty()) break

            val changed = batch.count { action(it.id) }
            if (changed == 0) break
            total += changed
        }
        return total
    }

    private companion object {
        const val ALL = "all"
        const val LIST_LIMIT = 20
        const val BATCH_SIZE = 100
    }
}
