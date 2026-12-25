package com.projectcitybuild.pcbridge.features.cosmetics.loadout

import com.projectcitybuild.pcbridge.runtime.state.data.Loadout
import java.util.UUID

/**
 * Saves the loadout of a player. When the loadout is saved, or can never be saved,
 * the implementation must call [Loadouts.onRecorded].
 */
fun interface LoadoutRecorder {
    suspend fun record(
        playerUUID: UUID,
        loadout: Loadout,
    )
}
