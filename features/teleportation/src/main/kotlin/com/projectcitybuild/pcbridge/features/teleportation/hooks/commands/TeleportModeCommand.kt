package com.projectcitybuild.pcbridge.features.teleportation.hooks.commands

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.features.teleportation.TeleportationPermissions
import com.projectcitybuild.pcbridge.features.teleportation.domain.repositories.TeleportModeRepository
import com.projectcitybuild.pcbridge.features.teleportation.teleportationTracer
import com.projectcitybuild.pcbridge.platform.paper.commands.BrigadierCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.arguments.Argument
import com.projectcitybuild.pcbridge.platform.paper.commands.command
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.executesSuspending
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.requirePlayer
import com.projectcitybuild.pcbridge.platform.paper.commands.requiresPermission
import com.projectcitybuild.pcbridge.runtime.commands.runCommandTracedSafely
import com.projectcitybuild.pcbridge.runtime.state.data.TeleportMode
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin

class TeleportModeCommand(
    private val plugin: Plugin,
    private val teleportModes: TeleportModeRepository,
) : BrigadierCommand {
    private val modeArgument = Argument.enumValue("mode", TeleportMode::class.java) { it.commandName }

    override val builder = command("mode") {
        description = "Shows or changes what happens when a player teleports to you"
        requiresPermission(TeleportationPermissions.MODE)
        argument(modeArgument) {
            executesSuspending(plugin) { context ->
                context.runCommandTracedSafely(teleportationTracer) {
                    change(context.source.requirePlayer(), modeArgument.get(context))
                }
            }
        }
        executesSuspending(plugin) { context ->
            context.runCommandTracedSafely(teleportationTracer) {
                show(context.source.requirePlayer())
            }
        }
    }

    private fun show(player: Player) {
        val mode = teleportModes.get(player.uniqueId)
        player.sendMessage(
            l10n.teleportation.teleportMode(
                mode = mode.commandName,
                description = mode.description,
            ),
        )
    }

    private suspend fun change(
        player: Player,
        mode: TeleportMode,
    ) {
        val message = if (teleportModes.set(player.uniqueId, mode)) {
            l10n.teleportation.teleportModeChanged(mode.commandName, mode.description)
        } else {
            l10n.teleportation.errorTeleportModeUnavailable
        }
        player.sendMessage(message)
    }
}

private val TeleportMode.commandName
    get() = name.lowercase()

private val TeleportMode.description
    get() = when (this) {
        TeleportMode.REQUEST -> l10n.teleportation.teleportModeRequestDescription
        TeleportMode.AUTO -> l10n.teleportation.teleportModeAutoDescription
        TeleportMode.OFF -> l10n.teleportation.teleportModeOffDescription
    }
