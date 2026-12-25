package com.projectcitybuild.pcbridge.features.cosmetics.wardrobe.domain.services

import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParserError
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxDelivery
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxEventHandler
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.io.IOException
import java.time.DateTimeException
import java.time.Instant
import java.util.UUID
import kotlin.time.Duration.Companion.seconds

/**
 * @param onRecorded Runs when PCB has the loadout, or can never accept it.
 */
class LoadoutOutboxHandler(
    private val send: suspend (playerUUID: UUID, cosmeticIds: List<String>, changedAt: Instant) -> Unit,
    private val onRecorded: suspend (playerUUID: UUID, changedAt: Instant) -> Unit,
) : OutboxEventHandler {
    override val eventType = LoadoutOutbox.EVENT_TYPE

    // Only the last loadout of a player has a use, and PCB keeps it.
    override val deleteAfterDelivery = true

    override suspend fun deliver(event: OutboxEvent): OutboxDelivery {
        val change = parse(event)
            ?: return OutboxDelivery.PermanentFailure("Stored loadout event is invalid")

        return try {
            send(change.playerUUID, change.cosmeticIds, change.changedAt)
            onRecorded(change.playerUUID, change.changedAt)
            OutboxDelivery.Delivered
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: ResponseParserError) {
            OutboxDelivery.PermanentFailure(failure.message ?: "Loadout API rejected the event")
        } catch (_: IOException) {
            OutboxDelivery.Retryable("Network failure while synchronizing loadout")
        } catch (failure: HttpException) {
            val code = failure.code()
            if (code == 408 || code == 429 || code >= 500) {
                OutboxDelivery.Retryable(
                    error = "HTTP $code while synchronizing loadout",
                    retryAfter = failure
                        .response()
                        ?.headers()
                        ?.get("Retry-After")
                        ?.toLongOrNull()
                        ?.coerceAtLeast(0)
                        ?.seconds,
                )
            } else {
                OutboxDelivery.PermanentFailure("HTTP $code while synchronizing loadout")
            }
        }
    }

    override suspend fun onPermanentFailure(
        event: OutboxEvent,
        error: String,
    ) {
        parse(event)?.let { onRecorded(it.playerUUID, it.changedAt) }
    }

    private fun parse(event: OutboxEvent): Change? = try {
        val payload = Json.decodeFromString(LoadoutPayload.serializer(), event.payload)
        Change(
            playerUUID = UUID.fromString(payload.playerUUID),
            cosmeticIds = payload.cosmeticIds,
            changedAt = Instant.parse(payload.changedAt),
        )
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: DateTimeException) {
        null
    }

    private class Change(
        val playerUUID: UUID,
        val cosmeticIds: List<String>,
        val changedAt: Instant,
    )
}
