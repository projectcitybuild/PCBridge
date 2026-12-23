package com.projectcitybuild.pcbridge.features.roles.hooks.placeholders

import com.projectcitybuild.pcbridge.core.observability.logging.log
import com.projectcitybuild.pcbridge.features.roles.domain.RolesFilter
import com.projectcitybuild.pcbridge.runtime.state.events.PlayerStateCreatedEvent
import com.projectcitybuild.pcbridge.runtime.state.events.PlayerStateUpdatedEvent
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import com.projectcitybuild.pcbridge.runtime.tablist.TabRenderer
import com.projectcitybuild.pcbridge.runtime.tablist.UpdatableTabPlaceholder
import net.kyori.adventure.text.Component
import org.bukkit.Server
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import java.util.UUID

class TabRoleListPlaceholder(
    private val rolesFilter: RolesFilter,
    private val session: SessionStore,
    private val server: Server,
    private val tabRenderer: TabRenderer,
) : UpdatableTabPlaceholder {
    override val placeholder: String = "group_list"

    override suspend fun value(player: Player): Component {
        val playerState = session.state.players[player.uniqueId]
        val roles = rolesFilter.filter(
            playerState?.syncedValue?.roles?.toSet() ?: emptySet(),
        )
        val roleNames = roles.values.mapNotNull { it.minecraftName }

        return Component.text(
            if (playerState == null) {
                "Unknown"
            } else if (roleNames.isEmpty()) {
                "Guest"
            } else {
                roleNames.joinToString(separator = ", ")
            },
        )
    }

    @EventHandler
    suspend fun onPlayerStateCreated(event: PlayerStateCreatedEvent) {
        log.debug { "PlayerStateCreatedEvent: updating tab role list for player" }
        update(event.playerUUID)
    }

    @EventHandler
    suspend fun onPlayerStateUpdated(event: PlayerStateUpdatedEvent) {
        if (event.prevState?.syncedValue?.roles == event.state.syncedValue?.roles) {
            return
        }
        log.debug { "PlayerStateUpdatedEvent: updating tab role list for player" }
        update(event.playerUUID)
    }

    private suspend fun update(playerUUID: UUID) {
        server.getPlayer(playerUUID)?.let { player ->
            tabRenderer.updateHeaderAndFooter(player)
        }
    }
}
