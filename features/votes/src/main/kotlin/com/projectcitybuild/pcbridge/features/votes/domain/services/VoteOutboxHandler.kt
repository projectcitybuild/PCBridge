package com.projectcitybuild.pcbridge.features.votes.domain.services

import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParserError
import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxDelivery
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxEventHandler
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.VoteHttpService
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.VoteRecordResult
import com.projectcitybuild.pcbridge.runtime.playerlookup.PlayerLookup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import okhttp3.Headers
import org.bukkit.Server
import retrofit2.HttpException
import java.io.IOException
import java.time.Clock
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID
import java.util.logging.Level
import java.util.logging.Logger
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toKotlinDuration

class VoteOutboxHandler(
    private val voteHttpService: VoteHttpService,
    private val playerLookup: PlayerLookup,
    private val server: Server,
    private val minecraftDispatcher: () -> CoroutineContext,
    private val logger: Logger,
    private val clock: Clock = Clock.systemUTC(),
) : OutboxEventHandler {
    override val eventType = EVENT_TYPE
    override val supportedPayloadVersions = setOf(1)

    override suspend fun deliver(event: OutboxEvent): OutboxDelivery {
        val eventData = parseEvent(event)
            ?: return OutboxDelivery.PermanentFailure("Stored vote event is invalid")

        return try {
            val playerUuid = playerLookup.findUuid(eventData.username)
                ?: return OutboxDelivery.PermanentFailure("Player not found")
            when (voteHttpService.recordEvent(eventData.toApiEnvelope(event.id, playerUuid.toString()))) {
                VoteRecordResult.CREATED -> {
                    try {
                        withContext(minecraftDispatcher()) {
                            server.broadcast(l10n.votes.announcement(eventData.username, eventData.serviceName))
                        }
                    } catch (failure: CancellationException) {
                        throw failure
                    } catch (failure: Exception) {
                        logger.log(
                            Level.WARNING,
                            "Vote ${event.id} was recorded, but its announcement failed",
                            failure,
                        )
                    }
                    OutboxDelivery.Delivered
                }
                VoteRecordResult.ALREADY_RECORDED -> {
                    OutboxDelivery.Delivered
                }
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: ResponseParserError) {
            OutboxDelivery.PermanentFailure(failure.message ?: "Vote API rejected the event")
        } catch (_: IOException) {
            OutboxDelivery.Retryable("Network failure while synchronizing vote")
        } catch (failure: HttpException) {
            val code = failure.code()
            if (code == 408 || code == 429 || code >= 500) {
                OutboxDelivery.Retryable(
                    error = "HTTP $code while synchronizing vote",
                    retryAfter = failure.response()?.headers()?.retryAfter(clock),
                )
            } else {
                OutboxDelivery.PermanentFailure("HTTP $code while synchronizing vote")
            }
        } catch (failure: Exception) {
            OutboxDelivery.Retryable(failure.message ?: failure.javaClass.simpleName)
        }
    }

    override suspend fun onPermanentFailure(
        event: OutboxEvent,
        error: String,
    ) {
        logger.log(Level.SEVERE, "Vote synchronization permanently failed for event ${event.id}: $error")
    }

    private fun parseEvent(event: OutboxEvent): VoteEvent? {
        val envelope = try {
            val element = JsonParser.parseString(event.payload)
            if (!element.isJsonObject) return null
            element.asJsonObject
        } catch (_: JsonParseException) {
            return null
        }
        if (envelope.string("event_id") != event.id.toString() ||
            envelope.string("event_type") != eventType
        ) {
            return null
        }
        val payload = envelope
            .get("payload")
            ?.takeIf { it.isJsonObject }
            ?.asJsonObject
            ?: return null
        val username = payload.string("username") ?: return null
        val serviceName = payload.string("service_name") ?: return null
        val address = payload.string("address") ?: return null
        val timestamp = payload
            .get("timestamp")
            ?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }
            ?.asLong
            ?: return null
        val additionalData = when (val value = payload.get("additional_data")) {
            null, is JsonNull -> null
            else -> value.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString ?: return null
        }
        if (timestamp < 0) return null

        return VoteEvent(
            username = username,
            serviceName = serviceName,
            address = address,
            timestamp = timestamp,
            additionalData = additionalData,
        )
    }

    private fun JsonObject.string(name: String): String? = get(name)
        ?.takeIf {
            it.isJsonPrimitive && it.asJsonPrimitive.isString
        }?.asString

    private fun VoteEvent.toApiEnvelope(
        eventId: UUID,
        playerUuid: String,
    ): String = JsonObject()
        .apply {
            addProperty("event_id", eventId.toString())
            addProperty("event_type", EVENT_TYPE)
            add(
                "payload",
                JsonObject().apply {
                    addProperty("player_uuid", playerUuid)
                    addProperty("username", this@toApiEnvelope.username)
                    addProperty("service_name", this@toApiEnvelope.serviceName)
                    addProperty("address", this@toApiEnvelope.address)
                    addProperty("timestamp", this@toApiEnvelope.timestamp)
                    add(
                        "additional_data",
                        this@toApiEnvelope.additionalData?.let(::JsonPrimitive) ?: JsonNull.INSTANCE,
                    )
                },
            )
        }.toString()

    private fun Headers.retryAfter(clock: Clock): Duration? {
        val value = get("Retry-After") ?: return null
        value.toLongOrNull()?.let { return it.coerceAtLeast(0).seconds }
        return runCatching {
            val retryAt = ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant()
            java.time.Duration
                .between(clock.instant(), retryAt)
                .coerceAtLeast(java.time.Duration.ZERO)
                .toKotlinDuration()
        }.getOrNull()
    }

    private data class VoteEvent(
        val username: String,
        val serviceName: String,
        val address: String,
        val timestamp: Long,
        val additionalData: String?,
    )

    private companion object {
        const val EVENT_TYPE = "minecraft.vote"
    }
}
