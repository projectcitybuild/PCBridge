package com.projectcitybuild.pcbridge.features.cosmetics.entities

import com.projectcitybuild.pcbridge.features.cosmetics.visibility.ViewerSet
import com.projectcitybuild.pcbridge.runtime.lifecycle.BackgroundService
import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownReason
import com.projectcitybuild.pcbridge.runtime.lifecycle.StartReason
import kotlinx.coroutines.withContext
import org.bukkit.Location
import org.bukkit.Server
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import kotlin.coroutines.CoroutineContext

/**
 * Makes the entities of cosmetics. Use it only on the main thread.
 *
 * The world does not save these entities, thus they cannot stay after a crash.
 * [CosmeticEntity.showTo] must be used, because no player sees them at first.
 */
class CosmeticEntities(
    private val server: Server,
    private val plugin: Plugin,
    private val minecraftDispatcher: () -> CoroutineContext,
) : BackgroundService {
    // Before the loop that uses the entities, thus this stops last.
    override val priority = 550

    private val active = mutableSetOf<CosmeticEntity<*>>()

    override suspend fun start(reason: StartReason) {
        if (reason != StartReason.ENGINE_SWAP) return

        // The previous engine possibly failed before it removed its entities.
        withContext(minecraftDispatcher()) {
            server.worlds.flatMap { it.entities }.filter { it.isCosmetic() }.forEach { it.remove() }
        }
    }

    override suspend fun stop(reason: ShutdownReason) {
        if (reason != ShutdownReason.ENGINE_SWAP) return

        withContext(minecraftDispatcher()) {
            active.toList().forEach { it.remove() }
        }
    }

    /**
     * @return null if a different plugin did not permit the entity.
     */
    fun <E : Entity> spawn(
        location: Location,
        type: Class<E>,
        configure: (E) -> Unit,
    ): CosmeticEntity<E>? {
        val entity = location.world.spawn(location, type) { entity ->
            // Set these before the server sends the entity to players.
            entity.addScoreboardTag(TAG)
            entity.isVisibleByDefault = false
            entity.isPersistent = false
            entity.isInvulnerable = true
            configure(entity)
        }
        if (!entity.isValid) return null

        active.removeIf { !it.isValid }
        return CosmeticEntity(entity, plugin) { active.remove(it) }.also { active.add(it) }
    }

    companion object {
        internal const val TAG = "pcbridge_cosmetic"
    }
}

fun Entity.isCosmetic() = CosmeticEntities.TAG in scoreboardTags

class CosmeticEntity<E : Entity>(
    val entity: E,
    private val plugin: Plugin,
    private val onRemove: (CosmeticEntity<E>) -> Unit,
) {
    private val viewers = ViewerSet()

    /**
     * False if the server removed the entity, for example with its chunk.
     */
    val isValid get() = entity.isValid

    /**
     * Shows the entity to [players], and hides it from all others.
     */
    fun showTo(players: Collection<Player>) {
        val change = viewers.update(players)
        change.added.forEach { it.showEntity(plugin, entity) }
        change.removed.forEach { it.hideEntity(plugin, entity) }
    }

    fun remove() {
        entity.remove()
        onRemove(this)
    }
}
