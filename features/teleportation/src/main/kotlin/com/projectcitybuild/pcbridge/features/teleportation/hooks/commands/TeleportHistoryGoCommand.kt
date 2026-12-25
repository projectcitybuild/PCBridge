package com.projectcitybuild.pcbridge.features.teleportation.hooks.commands

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.features.teleportation.domain.data.TeleportHistoryEnd
import com.projectcitybuild.pcbridge.features.teleportation.domain.services.TeleportHistoryService
import com.projectcitybuild.pcbridge.features.teleportation.teleportationTracer
import com.projectcitybuild.pcbridge.platform.paper.commands.BrigadierCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.arguments.Argument
import com.projectcitybuild.pcbridge.platform.paper.commands.command
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.executesSuspending
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.requirePlayer
import com.projectcitybuild.pcbridge.runtime.commands.runCommandTracedSafely
import org.bukkit.plugin.Plugin
import java.util.UUID

/**
 * The command that runs when a player clicks a location in the history.
 */
class TeleportHistoryGoCommand(
    private val plugin: Plugin,
    private val history: TeleportHistoryService,
) : BrigadierCommand {
    private val idArgument = Argument.word("id")
    private val endArgument = Argument.enumValue("location", TeleportHistoryEnd::class.java) { it.commandName }

    override val builder = command("go") {
        description = "Teleports to a location in your teleport history"
        argument(idArgument) {
            argument(endArgument) {
                executesSuspending(plugin) { context ->
                    context.runCommandTracedSafely(teleportationTracer) {
                        val player = context.source.requirePlayer()
                        val id = parseId(idArgument.get(context))
                        if (id == null) {
                            player.sendMessage(l10n.teleportation.errorTeleportHistoryEntryMissing)
                        } else {
                            history.jump(player, id, endArgument.get(context))
                        }
                    }
                }
            }
        }
    }

    private fun parseId(input: String): UUID? = try {
        UUID.fromString(input)
    } catch (_: IllegalArgumentException) {
        null
    }
}
