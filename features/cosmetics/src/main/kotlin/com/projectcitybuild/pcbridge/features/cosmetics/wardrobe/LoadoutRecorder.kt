package com.projectcitybuild.pcbridge.features.cosmetics.wardrobe

import com.projectcitybuild.pcbridge.runtime.state.data.Loadout
import java.util.UUID

/**
 * Saves the loadout of a player. When the loadout is saved, or can never be saved,
 * the implementation must call [Wardrobe.onRecorded].
 */
fun interface LoadoutRecorder {
    suspend fun record(
        playerUUID: UUID,
        loadout: Loadout,
    )
}
