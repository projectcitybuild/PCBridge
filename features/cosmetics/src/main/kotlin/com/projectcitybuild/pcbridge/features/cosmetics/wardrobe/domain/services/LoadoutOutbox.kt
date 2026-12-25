package com.projectcitybuild.pcbridge.features.cosmetics.wardrobe.domain.services

import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.outbox.services.ReliableEventOutbox
import com.projectcitybuild.pcbridge.features.cosmetics.wardrobe.LoadoutRecorder
import com.projectcitybuild.pcbridge.runtime.state.data.Loadout
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Clock
import java.util.UUID

/**
 * Puts each loadout in the outbox, which sends it to PCB. An event contains the
 * full loadout, thus a new event replaces an event that is not sent.
 */
class LoadoutOutbox(
    private val outbox: ReliableEventOutbox,
    private val clock: Clock = Clock.systemUTC(),
) : LoadoutRecorder {
    override suspend fun record(
        playerUUID: UUID,
        loadout: Loadout,
    ) {
        val payload = LoadoutPayload(
            playerUUID = playerUUID.toString(),
            cosmeticIds = loadout.cosmeticIds,
            changedAt = loadout.changedAt.toString(),
        )
        outbox.enqueue(
            OutboxEvent(
                id = UUID.randomUUID(),
                eventType = EVENT_TYPE,
                payload = Json.encodeToString(LoadoutPayload.serializer(), payload),
                payloadVersion = 1,
                createdAt = clock.instant(),
                coalescingKey = "$EVENT_TYPE:$playerUUID",
            ),
        )
    }

    companion object {
        const val EVENT_TYPE = "player.loadout"
    }
}

@Serializable
internal data class LoadoutPayload(
    val playerUUID: String,
    val cosmeticIds: List<String>,
    val changedAt: String,
)
