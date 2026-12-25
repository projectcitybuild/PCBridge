package com.projectcitybuild.pcbridge.runtime.state.data

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionLoadoutData
import java.time.Instant
import java.time.OffsetDateTime

/**
 * The cosmetics that a player selected.
 *
 * @param cosmeticIds Can contain cosmetics that the player does not own now, or
 * that this version does not know. The player gets them back when they own them
 * again.
 */
data class Loadout(
    val cosmeticIds: List<String>,
    val changedAt: Instant,
)

/**
 * PCB can send an old loadout while a change waits in the outbox, thus the later
 * change is the correct one.
 */
fun latestLoadout(
    first: Loadout?,
    second: Loadout?,
): Loadout? = listOfNotNull(first, second).maxByOrNull { it.changedAt }

fun MinecraftConnectionLoadoutData.toDomain() = Loadout(
    cosmeticIds = cosmeticIds,
    changedAt = OffsetDateTime.parse(changedAt).toInstant(),
)
