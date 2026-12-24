package com.projectcitybuild.pcbridge.features.teleportation.hooks.commands

import com.projectcitybuild.pcbridge.features.teleportation.domain.services.TeleportService
import com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.legacy.BackCommand
import com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.legacy.JumpCommand
import com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.legacy.RtpCommand
import com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.legacy.TopCommand
import com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.legacy.TpAcceptCommand
import com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.legacy.TpAllCommand
import com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.legacy.TpCancelCommand
import com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.legacy.TpDenyCommand
import com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.legacy.TpHereCommand
import com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.legacy.TpPosCommand
import com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.legacy.TpaCommand
import com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.legacy.TpaHereCommand
import com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.legacy.TpoCommand
import com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.legacy.TpoHereCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.BrigadierCommand
import org.bukkit.Server
import org.bukkit.plugin.Plugin

/**
 * The commands that players know from Essentials.
 */
class TeleportLegacyCommands(
    private val plugin: Plugin,
    private val server: Server,
    private val teleportService: TeleportService,
) {
    fun commands(includeTeleportationCommands: Boolean = true): List<BrigadierCommand> = buildList {
        if (includeTeleportationCommands) {
            add(TpHereCommand(plugin, server, teleportService))
            add(TpaCommand(plugin, server, teleportService))
            add(TpaHereCommand(plugin, server, teleportService))
            listOf("tpaccept", "tpyes").forEach { add(TpAcceptCommand(it, plugin, server, teleportService)) }
            listOf("tpdeny", "tpno").forEach { add(TpDenyCommand(it, plugin, server, teleportService)) }
            listOf("tpcancel", "tpacancel").forEach { add(TpCancelCommand(it, plugin, server, teleportService)) }
            add(TpoCommand(plugin, server, teleportService))
            add(TpoHereCommand(plugin, server, teleportService))
            add(TpAllCommand(plugin, server, teleportService))
            add(TpPosCommand(plugin, teleportService))
            add(TopCommand(plugin, teleportService))
            add(JumpCommand(plugin, teleportService))
        }
        add(BackCommand(plugin, server, teleportService))
        add(RtpCommand(plugin, teleportService))
    }
}
