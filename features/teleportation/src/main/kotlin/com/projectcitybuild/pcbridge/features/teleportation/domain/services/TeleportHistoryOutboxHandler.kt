package com.projectcitybuild.pcbridge.features.teleportation.domain.services

import com.google.gson.Gson
import com.google.gson.JsonParseException
import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParserError
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxDelivery
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxEventHandler
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerTeleportIngestStoreRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerTeleportIngestStoreRequestTeleportsInner
import kotlinx.coroutines.CancellationException
import retrofit2.HttpException
import java.io.IOException
import kotlin.time.Duration.Companion.seconds

/**
 * Sends one teleport in each request, because PCB refuses all teleports of a
 * request if one of them is not valid.
 */
class TeleportHistoryOutboxHandler(
    private val send: suspend (MinecraftPlayerTeleportIngestStoreRequest) -> Unit,
) : OutboxEventHandler {
    override val eventType = TeleportHistoryOutbox.EVENT_TYPE

    // PCB keeps the history, thus the locations of players must not stay here
    override val deleteAfterDelivery = true

    override suspend fun deliver(event: OutboxEvent): OutboxDelivery {
        val teleport = parse(event)
            ?: return OutboxDelivery.PermanentFailure("Stored teleport event is invalid")

        return try {
            send(MinecraftPlayerTeleportIngestStoreRequest(listOf(teleport)))
            OutboxDelivery.Delivered
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: ResponseParserError) {
            OutboxDelivery.PermanentFailure(failure.message ?: "Teleport API rejected the event")
        } catch (_: IOException) {
            OutboxDelivery.Retryable("Network failure while synchronizing teleport")
        } catch (failure: HttpException) {
            val code = failure.code()
            if (code == 408 || code == 429 || code >= 500) {
                OutboxDelivery.Retryable(
                    error = "HTTP $code while synchronizing teleport",
                    retryAfter = failure
                        .response()
                        ?.headers()
                        ?.get("Retry-After")
                        ?.toLongOrNull()
                        ?.coerceAtLeast(0)
                        ?.seconds,
                )
            } else {
                OutboxDelivery.PermanentFailure("HTTP $code while synchronizing teleport")
            }
        }
    }

    private fun parse(event: OutboxEvent): MinecraftPlayerTeleportIngestStoreRequestTeleportsInner? = try {
        Gson()
            .fromJson(event.payload, MinecraftPlayerTeleportIngestStoreRequestTeleportsInner::class.java)
            ?.takeIf { it.id == event.id }
    } catch (_: JsonParseException) {
        null
    }
}
