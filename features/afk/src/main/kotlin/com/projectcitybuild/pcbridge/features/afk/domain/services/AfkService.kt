package com.projectcitybuild.pcbridge.features.afk.domain.services

import com.projectcitybuild.pcbridge.core.datetime.services.LocalizedTime
import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.platform.paper.events.SpigotEventBroadcaster
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSession
import com.projectcitybuild.pcbridge.runtime.state.events.PlayerStateUpdatedEvent
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import kotlinx.coroutines.withContext
import org.bukkit.Server
import org.bukkit.entity.Player
import java.time.Duration
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.CoroutineContext

class AfkService(
    private val server: Server,
    private val session: SessionStore,
    private val eventBroadcaster: SpigotEventBroadcaster,
    private val localizedTime: LocalizedTime,
    private val minecraftDispatcher: () -> CoroutineContext,
) {
    private val lastActivity = ConcurrentHashMap<UUID, Instant>()

    suspend fun toggle(
        player: Player,
        message: String? = null,
    ) {
        recordTime(player.uniqueId)
        val afk = session.state.players[player.uniqueId]?.afk ?: return
        setAfk(player, !afk, message)
    }

    /**
     * The player did something, thus they are not AFK.
     */
    suspend fun onActivity(player: Player) {
        recordTime(player.uniqueId)
        if (session.state.players[player.uniqueId]?.afk == true) {
            setAfk(player, false)
        }
    }

    suspend fun markIdlePlayers() {
        val players = withContext(minecraftDispatcher()) { server.onlinePlayers.toList() }
        val now = localizedTime.nowInstant()

        players.forEach { player ->
            // A player without a record joined before this engine started
            val last = lastActivity.putIfAbsent(player.uniqueId, now) ?: return@forEach
            if (Duration.between(last, now) >= IDLE_TIMEOUT) {
                setAfk(player, true)
            }
        }
    }

    fun recordTime(uuid: UUID) {
        lastActivity[uuid] = localizedTime.nowInstant()
    }

    fun forget(uuid: UUID) {
        lastActivity.remove(uuid)
    }

    private suspend fun setAfk(
        player: Player,
        afk: Boolean,
        message: String? = null,
    ) {
        var change: Pair<PlayerSession, PlayerSession>? = null
        session.mutate { state ->
            val current = state.players[player.uniqueId]
            if (current == null || current.afk == afk) return@mutate state

            val next = current.copy(afkStartedAt = if (afk) localizedTime.nowInstant() else null)
            change = current to next
            state.copy(players = state.players + (player.uniqueId to next))
        }
        val (previous, next) = change ?: return

        withContext(minecraftDispatcher()) {
            // An AFK player must not stop the others from skipping the night
            player.isSleepingIgnored = afk

            val name = player.displayName()
            server.broadcast(
                when {
                    !afk -> l10n.afk.noLongerAfk(name)
                    message != null -> l10n.afk.nowAfkWithMessage(name, message)
                    else -> l10n.afk.nowAfk(name)
                },
            )
        }
        eventBroadcaster.broadcast(
            PlayerStateUpdatedEvent(
                prevState = previous,
                state = next,
                playerUUID = player.uniqueId,
            ),
        )
    }

    companion object {
        val IDLE_TIMEOUT: Duration = Duration.ofMinutes(5)
    }
}
