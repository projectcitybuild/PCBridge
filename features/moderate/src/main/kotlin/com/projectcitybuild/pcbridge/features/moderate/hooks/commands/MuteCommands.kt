package com.projectcitybuild.pcbridge.features.moderate.hooks.commands

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.PlayerHttpService
import com.projectcitybuild.pcbridge.runtime.playerlookup.PlayerLookup
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import org.bukkit.Server
import org.bukkit.plugin.Plugin

class MuteCommands(
    private val plugin: Plugin,
    private val server: Server,
    private val playerLookup: PlayerLookup,
    private val playerHttpService: PlayerHttpService,
    private val session: SessionStore,
) {
    fun commands() = listOf(true, false).map { muted ->
        MuteCommand(muted, plugin, server, playerLookup, playerHttpService, session)
    }
}
