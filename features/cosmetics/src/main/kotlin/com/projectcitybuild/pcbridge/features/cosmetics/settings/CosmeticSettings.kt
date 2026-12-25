package com.projectcitybuild.pcbridge.features.cosmetics.settings

import com.projectcitybuild.pcbridge.runtime.state.store.Store
import com.projectcitybuild.pcbridge.runtime.state.store.featureStateKey
import java.util.UUID

data class CosmeticSettingsState(
    val hidesOthers: Set<String> = emptySet(),
)

val cosmeticSettingsStateKey = featureStateKey(
    name = "cosmetic-settings",
    default = CosmeticSettingsState(),
)

/**
 * Tells which players do not want to see the effects of other players.
 *
 * The [Store] parses JSON for each read, thus this class keeps a copy. The tick
 * loop reads it for each viewer.
 */
class CosmeticSettings(
    private val store: Store,
) {
    @Volatile
    private var hidesOthers: Set<UUID>? = null

    fun showsOthers(playerUUID: UUID): Boolean = playerUUID !in (hidesOthers ?: load())

    suspend fun setShowsOthers(
        playerUUID: UUID,
        isShown: Boolean,
    ) {
        val id = playerUUID.toString()
        val state = store.mutate(cosmeticSettingsStateKey) { state ->
            state.copy(hidesOthers = if (isShown) state.hidesOthers - id else state.hidesOthers + id)
        }
        hidesOthers = state.toUuids()
    }

    private fun load() = store.state(cosmeticSettingsStateKey).toUuids().also { hidesOthers = it }

    private fun CosmeticSettingsState.toUuids() = hidesOthers.map(UUID::fromString).toSet()
}
