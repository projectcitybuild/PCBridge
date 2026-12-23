package com.projectcitybuild.pcbridge.features.afk.hooks.commands

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.features.afk.afkTracer
import com.projectcitybuild.pcbridge.features.afk.domain.services.AfkService
import com.projectcitybuild.pcbridge.platform.paper.commands.BrigadierCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.CommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.paper.commands.PaperCommandContext
import com.projectcitybuild.pcbridge.platform.paper.commands.PluginCommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.paper.commands.arguments.Argument
import com.projectcitybuild.pcbridge.platform.paper.commands.command
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.executesSuspending
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.requirePlayer
import com.projectcitybuild.pcbridge.runtime.commands.runCommandTracedSafely
import org.bukkit.plugin.Plugin

class AfkCommand(
    private val plugin: Plugin,
    private val afkService: AfkService,
    private val commandTaskExecutor: CommandTaskExecutor = PluginCommandTaskExecutor(plugin),
) : BrigadierCommand {
    private val messageArgument = Argument.greedyString("message")

    override val builder = command("afk") {
        description = l10n.afk.afkCommandDescription
        executesSuspending(commandTaskExecutor) { execute(it, message = null) }
        argument(messageArgument) {
            executesSuspending(commandTaskExecutor) { execute(it, messageArgument.get(it)) }
        }
    }

    private suspend fun execute(
        context: PaperCommandContext,
        message: String?,
    ) = context.runCommandTracedSafely(afkTracer) {
        afkService.toggle(context.source.requirePlayer(), message)
    }
}
