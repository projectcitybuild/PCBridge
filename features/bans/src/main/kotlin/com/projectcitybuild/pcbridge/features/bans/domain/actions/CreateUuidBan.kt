package com.projectcitybuild.pcbridge.features.bans.domain.actions

import com.google.gson.Gson
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.PlayerBanStoreRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.PlayerBanStoreRequestPayload
import com.projectcitybuild.pcbridge.features.bans.bansTracer
import com.projectcitybuild.pcbridge.features.bans.domain.LocalBanStore
import com.projectcitybuild.pcbridge.features.bans.domain.data.LocalBan
import com.projectcitybuild.pcbridge.features.bans.domain.data.LocalBanAlreadyExists
import com.projectcitybuild.pcbridge.runtime.playerlookup.PlayerLookup
import java.time.Clock
import java.util.UUID

class CreateUuidBan(
    private val playerLookup: PlayerLookup,
    private val localBanStore: LocalBanStore,
    private val clock: Clock = Clock.systemUTC(),
) {
    data class Creation(
        val ban: LocalBan,
        val bannedUuid: UUID,
        val eventId: UUID,
    )

    class PlayerNotFound : Exception()

    class PlayerAlreadyBanned : Exception()

    class InvalidBanInput(
        message: String?,
    ) : Exception(message)

    suspend fun create(
        bannedAlias: String,
        bannerUuid: UUID?,
        bannerAlias: String?,
        reason: String,
        additionalInfo: String?,
    ): Creation = bansTracer.trace("CreateUuidBan.create") {
        val uuid = playerLookup.findUuid(alias = bannedAlias)
            ?: throw PlayerNotFound()

        val createdAt = clock.instant()
        localBanStore.findActiveByUuid(uuid, createdAt)?.let {
            throw PlayerAlreadyBanned()
        }
        val eventId = UUID.randomUUID()
        val ban = LocalBan(
            eventId = eventId,
            playerUuid = uuid,
            playerAlias = bannedAlias,
            bannerUuid = bannerUuid,
            bannerAlias = bannerAlias,
            reason = reason,
            additionalInfo = additionalInfo,
            createdAt = createdAt,
        )
        try {
            val storedBan = localBanStore.createBanAndOutboxEvent(ban) { versionedBan ->
                OutboxEvent(
                    id = eventId,
                    eventType = BAN_EVENT_TYPE,
                    payload = banEventPayload(versionedBan),
                    payloadVersion = 1,
                    createdAt = createdAt,
                    nextAttemptAt = createdAt,
                )
            }
            return@trace Creation(
                ban = storedBan,
                bannedUuid = uuid,
                eventId = eventId,
            )
        } catch (_: LocalBanAlreadyExists) {
            throw PlayerAlreadyBanned()
        }
    }

    private fun banEventPayload(ban: LocalBan): String = Gson().toJson(
        PlayerBanStoreRequest(
            eventId = ban.eventId,
            eventType = PlayerBanStoreRequest.EventType.banPeriodCreate,
            payload = PlayerBanStoreRequestPayload(
                bannedUuid = ban.playerUuid,
                bannedAlias = ban.playerAlias,
                bannerUuid = ban.bannerUuid,
                bannerAlias = ban.bannerAlias,
                reason = ban.reason,
                additionalInfo = ban.additionalInfo,
                createdAt = ban.createdAt.toString(),
                stateVersion = ban.stateVersion,
            ),
        ),
    )

    private companion object {
        const val BAN_EVENT_TYPE = "ban.create"
    }
}
