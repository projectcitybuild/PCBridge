package com.projectcitybuild.pcbridge.features.cosmetics.wardrobe

import com.projectcitybuild.pcbridge.features.cosmetics.catalogue.Cosmetic
import com.projectcitybuild.pcbridge.features.cosmetics.catalogue.CosmeticCatalogue
import com.projectcitybuild.pcbridge.features.cosmetics.catalogue.CosmeticSlot
import com.projectcitybuild.pcbridge.runtime.state.data.Loadout
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSyncedState
import com.projectcitybuild.pcbridge.runtime.state.data.latestLoadout
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

enum class EquipResult {
    EQUIPPED,
    NOT_OWNED,
    UNKNOWN_COSMETIC,

    /** PCB did not send the data of the player, thus their cosmetics are unknown. */
    PLAYER_DATA_UNAVAILABLE,
}

/**
 * Tells which cosmetics each player owns and wears.
 *
 * The reads use only memory, do not wait, and are safe on all threads. Thus chat
 * renderers and tick loops can call them.
 */
class Wardrobe(
    private val catalogue: CosmeticCatalogue,
    private val session: SessionStore,
    private val recorder: LoadoutRecorder,
    private val clock: Clock = Clock.systemUTC(),
) {
    /**
     * The changes that PCB possibly does not have. A sync or a new connection
     * can put an older loadout in the session.
     */
    private val changes = ConcurrentHashMap<UUID, Change>()
    private val resolved = ConcurrentHashMap<UUID, ResolvedLoadout>()
    private val mutex = Mutex()

    /**
     * Gets the style of the cosmetic to show in [slot], or null if the player
     * wears none, or does not own it now.
     */
    fun <S : Any> worn(
        playerUUID: UUID,
        slot: CosmeticSlot<S>,
    ): S? = wornCosmetic(playerUUID, slot)?.style

    fun <S : Any> wornCosmetic(
        playerUUID: UUID,
        slot: CosmeticSlot<S>,
    ): Cosmetic<S>? {
        val worn = resolve(playerUUID)?.wornBySlot?.get(slot.name) ?: return null
        if (worn.cosmetic.slot !== slot || worn.isExpiredAt(clock.instant())) return null

        // The slot is the same instance, thus the cosmetic has its type.
        @Suppress("UNCHECKED_CAST")
        return worn.cosmetic as Cosmetic<S>
    }

    /**
     * Gets the cosmetics that this version can show and that the player owns now.
     */
    fun owned(playerUUID: UUID): List<Cosmetic<*>> {
        val synced = synced(playerUUID) ?: return emptyList()
        val now = clock.instant()
        val ids = synced.cosmetics.filter { it.isActiveAt(now) }.map { it.id }.toSet()
        return catalogue.current.all.filter { it.id in ids }
    }

    /**
     * Puts on a cosmetic, in place of the cosmetic that is in the same slot.
     *
     * [cosmeticId] can come from a player, thus this function examines it.
     */
    suspend fun equip(
        playerUUID: UUID,
        cosmeticId: String,
    ): EquipResult = mutex.withLock {
        val cosmetic = catalogue.find(cosmeticId) ?: return EquipResult.UNKNOWN_COSMETIC
        val synced = synced(playerUUID) ?: return EquipResult.PLAYER_DATA_UNAVAILABLE
        if (!synced.owns(cosmetic)) return EquipResult.NOT_OWNED

        val current = loadout(playerUUID, synced)
        if (current == null || cosmetic.id !in current.cosmeticIds) {
            save(playerUUID, current, current.without(cosmetic.slot) + cosmetic.id)
        }
        EquipResult.EQUIPPED
    }

    /**
     * Empties a slot. This is possible for a cosmetic that the player does not
     * own now.
     *
     * @return false if the slot was already empty, or if the data of the player
     * is not available.
     */
    suspend fun unequip(
        playerUUID: UUID,
        slot: CosmeticSlot<*>,
    ): Boolean = mutex.withLock {
        val synced = synced(playerUUID) ?: return false
        val current = loadout(playerUUID, synced)
        val remaining = current.without(slot)
        if (remaining.size == current?.cosmeticIds.orEmpty().size) return false

        save(playerUUID, current, remaining)
        true
    }

    /**
     * Tells that [LoadoutRecorder] completed its work for the change of this time.
     */
    suspend fun onRecorded(
        playerUUID: UUID,
        changedAt: Instant,
    ) = mutex.withLock {
        val change = changes[playerUUID] ?: return@withLock
        if (change.loadout.changedAt != changedAt) return@withLock

        if (playerUUID in session.state.players) {
            // A sync that started before this can still bring an older loadout.
            changes[playerUUID] = change.copy(isRecorded = true)
        } else {
            changes.remove(playerUUID)
        }
    }

    /**
     * Releases the memory of a player who left. Keeps a change that PCB does not
     * have, because the player can connect again before the outbox sends it.
     */
    suspend fun onPlayerLeft(playerUUID: UUID) = mutex.withLock {
        resolved.remove(playerUUID)
        if (changes[playerUUID]?.isRecorded == true) changes.remove(playerUUID)
    }

    private suspend fun save(
        playerUUID: UUID,
        current: Loadout?,
        cosmeticIds: List<String>,
    ) {
        // PCB saves milliseconds, and ignores a change that is not later.
        val now = clock.instant().truncatedTo(ChronoUnit.MILLIS)
        val loadout = Loadout(
            cosmeticIds = cosmeticIds,
            changedAt = current?.let { maxOf(now, it.changedAt.plusMillis(1)) } ?: now,
        )
        // If this throws, the player keeps the loadout that PCB has.
        recorder.record(playerUUID, loadout)
        changes[playerUUID] = Change(loadout)

        // The session goes to the next engine in a hot reload.
        session.mutate { state ->
            val latest = state.players[playerUUID] ?: return@mutate state
            val synced = latest.syncedValue ?: return@mutate state
            state.copy(players = state.players + (playerUUID to latest.copy(synced = synced.copy(loadout = loadout))))
        }
    }

    /**
     * Uses the previous result if its sources are the same objects. The session
     * and the catalogue make new objects for each change, thus no listener must clear this cache.
     */
    private fun resolve(playerUUID: UUID): ResolvedLoadout? {
        val synced = synced(playerUUID) ?: return null
        val loadout = loadout(playerUUID, synced)
        val cosmetics = catalogue.current
        resolved[playerUUID]
            ?.takeIf { it.synced === synced && it.loadout === loadout && it.cosmetics === cosmetics }
            ?.let { return it }

        val ownedById = synced.cosmetics.associateBy { it.id }
        val wornBySlot = loadout?.cosmeticIds.orEmpty()
            .mapNotNull { id ->
                val cosmetic = cosmetics.find(id) ?: return@mapNotNull null
                val owned = ownedById[id] ?: return@mapNotNull null
                WornCosmetic(cosmetic, owned.expiresAt)
            }
            .associateBy { it.cosmetic.slot.name }

        return ResolvedLoadout(synced, loadout, cosmetics, wornBySlot).also { resolved[playerUUID] = it }
    }

    private fun synced(playerUUID: UUID) = session.state.players[playerUUID]?.syncedValue

    private fun loadout(
        playerUUID: UUID,
        synced: PlayerSyncedState.Valid,
    ) = latestLoadout(changes[playerUUID]?.loadout, synced.loadout)

    private fun PlayerSyncedState.Valid.owns(cosmetic: Cosmetic<*>): Boolean {
        val now = clock.instant()
        return cosmetics.any { it.id == cosmetic.id && it.isActiveAt(now) }
    }

    /**
     * Compares the names, because a different version can add a cosmetic that the
     * catalogue does not contain.
     */
    private fun Loadout?.without(slot: CosmeticSlot<*>) = this?.cosmeticIds.orEmpty()
        .filterNot { it.substringBefore('.') == slot.name }

    private data class Change(
        val loadout: Loadout,
        val isRecorded: Boolean = false,
    )

    private class ResolvedLoadout(
        val synced: PlayerSyncedState.Valid,
        val loadout: Loadout?,
        val cosmetics: CosmeticCatalogue.Snapshot,
        val wornBySlot: Map<String, WornCosmetic>,
    )

    private class WornCosmetic(
        val cosmetic: Cosmetic<*>,
        private val expiresAt: Instant?,
    ) {
        fun isExpiredAt(now: Instant) = expiresAt != null && now >= expiresAt
    }
}
