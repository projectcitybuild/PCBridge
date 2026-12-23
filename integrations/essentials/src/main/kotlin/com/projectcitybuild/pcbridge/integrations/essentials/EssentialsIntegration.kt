package com.projectcitybuild.pcbridge.integrations.essentials

import com.earth2me.essentials.Essentials
import com.github.shynixn.mccoroutine.bukkit.registerSuspendingEvents
import com.projectcitybuild.pcbridge.core.datetime.services.LocalizedTime
import com.projectcitybuild.pcbridge.core.observability.logging.log
import com.projectcitybuild.pcbridge.core.observability.logging.logSync
import com.projectcitybuild.pcbridge.core.observability.tracing.TracerFactory
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.MinecraftPlayerNicknameChangeHttpService
import com.projectcitybuild.pcbridge.platform.paper.events.SpigotEventBroadcaster
import com.projectcitybuild.pcbridge.runtime.integrations.PaperIntegration
import com.projectcitybuild.pcbridge.runtime.listeners.traced
import com.projectcitybuild.pcbridge.runtime.listeners.tracedSync
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSession
import com.projectcitybuild.pcbridge.runtime.state.events.PlayerStateUpdatedEvent
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import com.projectcitybuild.pcbridge.runtime.tablist.TabRenderer
import com.projectcitybuild.pcbridge.runtime.teleportation.events.PlayerPreTeleportEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import net.ess3.api.events.AfkStatusChangeEvent
import net.ess3.api.events.NickChangeEvent
import org.bukkit.Server
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.HandlerList
import org.bukkit.event.Listener
import org.bukkit.plugin.java.JavaPlugin

class EssentialsIntegration(
    private val plugin: JavaPlugin,
    private val server: Server,
    private val session: SessionStore,
    private val eventBroadcaster: SpigotEventBroadcaster,
    private val tabRenderer: TabRenderer,
    private val localizedTime: LocalizedTime,
    private val nicknameChangeHttpService: MinecraftPlayerNicknameChangeHttpService,
) : PaperIntegration,
    Listener {
    override val priority = 200

    private var essentials: Essentials? = null
    private val tracer = TracerFactory.make("integrations.essentials")

    override suspend fun enable() {
        try {
            val integratedPlugin = server.pluginManager.getPlugin("Essentials")
            if (integratedPlugin == null) {
                log.warn { "Cannot find Essentials. Disabling integration" }
                return
            }
            check(integratedPlugin is Essentials) {
                "Found Essentials plugin but cannot cast to Essentials class"
            }
            essentials = integratedPlugin
            plugin.server.pluginManager.registerSuspendingEvents(this, plugin)
            log.info { "Essentials integration enabled" }
        } catch (failure: Throwable) {
            try {
                disable()
            } catch (cleanupFailure: Throwable) {
                failure.addSuppressed(cleanupFailure)
            }
            if (failure !is CancellationException) {
                log.error(failure) { "Failed to enable Essentials integration" }
            }
            throw failure
        }
    }

    override fun disable() {
        HandlerList.unregisterAll(this)
        essentials = null
    }

    /**
     * Sets the location before the teleport as the player's last known
     * location in Essentials
     */
    @EventHandler
    fun onPlayerPreTeleport(event: PlayerPreTeleportEvent) = event.tracedSync(tracer, this::class.java) {
        if (essentials == null) {
            logSync.warn { "Essentials integration disabled but it's still listening to events" }
            return@tracedSync
        }
        essentials!!
            .getUser(event.player)
            .setLastLocation(event.previousLocation)

        logSync.debug { "Registered last location for ${event.player.name} with Essentials" }
    }

    @EventHandler
    fun onPlayerAFKStatusChange(event: AfkStatusChangeEvent) = event.tracedSync(tracer, this::class.java) {
        if (essentials == null) {
            logSync.warn { "Essentials integration disabled but it's still listening to events" }
            return@tracedSync
        }
        logSync.info { "Player AFK status changed (${event.value}, ${event.cause})" }

        val playerUuid = event.affected.uuid
        runBlocking {
            val afkStartedAt = if (event.value) localizedTime.nowInstant() else null
            var previous: PlayerSession? = null
            var updated: PlayerSession? = null
            session.mutate { state ->
                // Copy the current session, thus a change since the read is kept.
                val current = state.players[playerUuid] ?: return@mutate state
                val next = current.copy(afkStartedAt = afkStartedAt)
                previous = current
                updated = next
                state.copy(players = state.players + mapOf(playerUuid to next))
            }
            val next = updated
            if (next != null) {
                eventBroadcaster.broadcast(
                    PlayerStateUpdatedEvent(
                        prevState = previous,
                        state = next,
                        playerUUID = playerUuid,
                    ),
                )
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    suspend fun onPlayerNicknameChange(event: NickChangeEvent) = event.traced(tracer, this::class.java) {
        val playerUuid = event.controller.uuid
        log.info { "Player nickname changed (${event.value}, $playerUuid)" }

        server.getPlayer(playerUuid)?.let { player ->
            tabRenderer.updatePlayerName(player)
        }

        nicknameChangeHttpService.record(playerUuid, event.value)
    }
}
