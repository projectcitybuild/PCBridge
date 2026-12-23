package com.projectcitybuild.pcbridge.features.gameplay.hooks.commands

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.permissions.PermissionNode
import com.projectcitybuild.pcbridge.features.gameplay.GameplayPermissions
import com.projectcitybuild.pcbridge.features.gameplay.domain.data.SpeedType
import com.projectcitybuild.pcbridge.features.gameplay.domain.services.PlayerSpeedService
import com.projectcitybuild.pcbridge.features.gameplay.gameplayTracer
import com.projectcitybuild.pcbridge.platform.paper.commands.BrigadierCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.CommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.paper.commands.PaperCommandContext
import com.projectcitybuild.pcbridge.platform.paper.commands.PluginCommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.paper.commands.arguments.Argument
import com.projectcitybuild.pcbridge.platform.paper.commands.command
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.executesSuspending
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.requirePlayer
import com.projectcitybuild.pcbridge.platform.paper.commands.requiresPermission
import com.projectcitybuild.pcbridge.runtime.commands.runCommandTracedSafely
import org.bukkit.Server
import org.bukkit.plugin.Plugin

/**
 * `/flyspeed` or `/walkspeed`, depending on [type].
 */
class SpeedCommand(
    private val type: SpeedType,
    plugin: Plugin,
    server: Server,
    private val speedService: PlayerSpeedService,
    private val taskExecutor: CommandTaskExecutor = PluginCommandTaskExecutor(plugin),
) : BrigadierCommand {
    private val speedArg = Argument.double("speed", min = SpeedType.MIN_SPEED, max = SpeedType.MAX_SPEED)
    private val playerArg = Argument.onlinePlayer("player", server)

    override val builder = command(if (type == SpeedType.FLY) "flyspeed" else "walkspeed") {
        description = when (type) {
            SpeedType.FLY -> l10n.gameplay.flySpeedCommandDescription
            SpeedType.WALK -> l10n.gameplay.walkSpeedCommandDescription
        }
        requiresPermission(permission())
        argument(speedArg) {
            argument(playerArg) {
                requiresPermission(othersPermission())
                executesSuspending(taskExecutor, ::execute)
            }
            executesSuspending(taskExecutor, ::execute)
        }
    }

    private fun permission(): PermissionNode = when (type) {
        SpeedType.FLY -> GameplayPermissions.FLY_SPEED
        SpeedType.WALK -> GameplayPermissions.WALK_SPEED
    }

    private fun othersPermission(): PermissionNode = when (type) {
        SpeedType.FLY -> GameplayPermissions.FLY_SPEED_OTHERS
        SpeedType.WALK -> GameplayPermissions.WALK_SPEED_OTHERS
    }

    private suspend fun execute(context: PaperCommandContext) = context.runCommandTracedSafely(gameplayTracer) { commandContext ->
        val target = playerArg.getOptional(commandContext) ?: commandContext.source.requirePlayer()
        val speed = speedArg.get(commandContext)
        speedService.set(target, type, speed)

        val message = when (type) {
            SpeedType.FLY -> l10n.gameplay.playerFlySpeedSet(target.name, speed)
            SpeedType.WALK -> l10n.gameplay.playerWalkSpeedSet(target.name, speed)
        }
        commandContext.source.sender.sendMessage(message)
    }
}
