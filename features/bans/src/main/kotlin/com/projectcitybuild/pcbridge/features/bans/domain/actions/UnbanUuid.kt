package com.projectcitybuild.pcbridge.features.bans.domain.actions

import com.google.gson.Gson
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.PlayerBanStoreRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.PlayerBanStoreRequestPayload
import com.projectcitybuild.pcbridge.features.bans.bansTracer
import com.projectcitybuild.pcbridge.features.bans.domain.LocalBanStore
import com.projectcitybuild.pcbridge.features.bans.domain.data.LocalBan
import com.projectcitybuild.pcbridge.runtime.playerlookup.PlayerLookup
import java.time.Clock
import java.util.UUID

class UnbanUuid(
    private val playerLookup: PlayerLookup,
    private val localBanStore: LocalBanStore,
    private val clock: Clock = Clock.systemUTC(),
) {
    class PlayerNotFound : Exception()

    class PlayerNotBanned : Exception()

    suspend fun unban(
        playerAlias: String,
        unbannerUuid: UUID?,
        unbannerAlias: String?,
    ): LocalBan = bansTracer.trace("UnbanUuid.unban") {
        val playerUuid = playerLookup.findUuid(alias = playerAlias)
            ?: throw PlayerNotFound()

        val eventId = UUID.randomUUID()
        val unbannedAt = clock.instant()

        localBanStore.unbanAndCreateOutboxEvent(
            eventId = eventId,
            playerUuid = playerUuid,
            playerAlias = playerAlias,
            unbannedAt = unbannedAt,
        ) { ban ->
            OutboxEvent(
                id = eventId,
                eventType = BAN_UNBAN_EVENT_TYPE,
                payload = Gson().toJson(
                    PlayerBanStoreRequest(
                        eventId = eventId,
                        eventType = PlayerBanStoreRequest.EventType.banPeriodUnban,
                        payload = PlayerBanStoreRequestPayload(
                            bannedUuid = ban.playerUuid,
                            bannedAlias = ban.playerAlias,
                            unbannerUuid = unbannerUuid,
                            unbannerAlias = unbannerAlias,
                            unbannedAt = unbannedAt.toString(),
                            stateVersion = ban.stateVersion,
                        ),
                    ),
                ),
                payloadVersion = 1,
                createdAt = unbannedAt,
                nextAttemptAt = unbannedAt,
            )
        } ?: throw PlayerNotBanned()
    }

    private companion object {
        const val BAN_UNBAN_EVENT_TYPE = "ban.unban"
    }
}
