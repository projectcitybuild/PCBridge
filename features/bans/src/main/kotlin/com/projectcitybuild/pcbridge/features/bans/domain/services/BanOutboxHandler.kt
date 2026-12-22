package com.projectcitybuild.pcbridge.features.bans.domain.services

import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParserError
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxDelivery
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxEventHandler
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.PlayerBanStore200Response
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.PlayerBanStoreRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.UuidBanHttpService
import com.projectcitybuild.pcbridge.features.bans.domain.LocalBanStore
import kotlinx.coroutines.CancellationException
import okhttp3.Headers
import retrofit2.HttpException
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.logging.Level
import java.util.logging.Logger
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toKotlinDuration

class BanOutboxHandler(
    private val uuidBanHttpService: UuidBanHttpService,
    private val localBanStore: LocalBanStore,
    private val logger: Logger,
    private val clock: Clock = Clock.systemUTC(),
) : OutboxEventHandler {
    override val eventType = EVENT_TYPE
    override val eventTypes = setOf(EVENT_TYPE, UNBAN_EVENT_TYPE)
    override val supportedPayloadVersions = setOf(1)

    override suspend fun deliver(event: OutboxEvent): OutboxDelivery {
        val parsed = try {
            val element = JsonParser.parseString(event.payload)
            if (!element.isJsonObject) {
                return OutboxDelivery.PermanentFailure("Stored ban event payload must be a JSON object")
            }
            val envelope = element.asJsonObject
            if (envelope.requiredString("event_id") != event.id.toString() ||
                envelope.requiredString("event_type") != event.eventType ||
                event.eventType !in eventTypes
            ) {
                return OutboxDelivery.PermanentFailure("Stored ban event envelope does not match its outbox record")
            }
            val payloadElement = envelope.get("payload")
            if (payloadElement == null || !payloadElement.isJsonObject) {
                return OutboxDelivery.PermanentFailure("Stored ban event has no object payload")
            }
            val payload = payloadElement.asJsonObject
            val stateVersion = payload.get("state_version")
            val parsedStateVersion = stateVersion.nonNegativeLong()
            if (event.eventType == UNBAN_EVENT_TYPE && parsedStateVersion == null) {
                return OutboxDelivery.PermanentFailure("Stored unban event has no valid state version")
            }
            if (stateVersion != null && parsedStateVersion == null) {
                return OutboxDelivery.PermanentFailure("Stored ban state version must be a non-negative integer")
            }

            val expiresAt = when (val expiration = payload.get("expires_at")) {
                null, is JsonNull -> {
                    null
                }
                else -> {
                    if (!expiration.isJsonPrimitive || !expiration.asJsonPrimitive.isString) {
                        return OutboxDelivery.PermanentFailure("Stored ban expiry must be an ISO-8601 string")
                    }
                    try {
                        Instant.parse(expiration.asString)
                    } catch (_: DateTimeParseException) {
                        return OutboxDelivery.PermanentFailure("Stored ban expiry is not a valid ISO-8601 timestamp")
                    }
                }
            }
            Triple(expiresAt, parsedStateVersion, Gson().fromJson(envelope, PlayerBanStoreRequest::class.java))
        } catch (_: JsonParseException) {
            return OutboxDelivery.PermanentFailure("Stored ban event payload is not valid JSON")
        }
        val (expiresAt, eventStateVersion, request) = parsed
        if (expiresAt != null && !expiresAt.isAfter(clock.instant())) {
            return OutboxDelivery.PermanentFailure("Ban expired before it could be synchronized")
        }

        return try {
            val response = uuidBanHttpService.createEvent(request)
            // Gson does not obey Kotlin null safety: an unknown status becomes null.
            val responseStatus: PlayerBanStore200Response.Status? = response.status
            if (responseStatus == null) {
                return OutboxDelivery.PermanentFailure("Ban API response has no valid status")
            }
            val responseVersion = response.stateVersion
            if (eventStateVersion == null) {
                if (responseStatus == PlayerBanStore200Response.Status.stale) {
                    return OutboxDelivery.PermanentFailure(
                        "Ban API stale response cannot confirm an unversioned event",
                    )
                }
                val hasBanId = response.id?.let { it > 0 } == true
                if (event.eventType != EVENT_TYPE ||
                    (!hasBanId && responseStatus != PlayerBanStore200Response.Status.duplicate)
                ) {
                    return OutboxDelivery.PermanentFailure("Legacy ban response did not contain a canonical ban ID")
                }
            } else {
                if (responseVersion == null) {
                    return OutboxDelivery.PermanentFailure("Ban API response did not confirm the requested state version")
                }
                if (responseStatus == PlayerBanStore200Response.Status.stale) {
                    if (responseVersion <= eventStateVersion) {
                        return OutboxDelivery.PermanentFailure(
                            "Ban API stale response did not report a newer state version",
                        )
                    }
                    val isBanned = response.isBanned
                        ?: return OutboxDelivery.PermanentFailure(
                            "Ban API stale response did not report the current ban state",
                        )
                    localBanStore.reconcileStaleState(
                        eventId = event.id,
                        stateVersion = eventStateVersion,
                        isBanned = isBanned,
                        reconciledAt = clock.instant(),
                    )
                    return OutboxDelivery.Delivered
                }
                if (responseVersion != eventStateVersion) {
                    return OutboxDelivery.PermanentFailure("Ban API response did not confirm the requested state version")
                }
            }
            localBanStore.removeAfterRemoteConfirmation(event.id)
            OutboxDelivery.Delivered
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: ResponseParserError) {
            OutboxDelivery.PermanentFailure(failure.message ?: failure.javaClass.simpleName)
        } catch (_: JsonParseException) {
            OutboxDelivery.PermanentFailure("Ban API response does not have the correct format")
        } catch (_: IOException) {
            OutboxDelivery.Retryable("Network failure while synchronizing ban")
        } catch (failure: HttpException) {
            val code = failure.code()
            if (code == 408 || code == 429 || code >= 500) {
                OutboxDelivery.Retryable(
                    error = "HTTP $code while synchronizing ban",
                    retryAfter = failure.response()?.headers()?.retryAfter(clock),
                )
            } else {
                OutboxDelivery.PermanentFailure("HTTP $code while synchronizing ban")
            }
        } catch (failure: Exception) {
            OutboxDelivery.Retryable(
                error = failure.message ?: failure.javaClass.simpleName,
            )
        }
    }

    override suspend fun onPermanentFailure(
        event: OutboxEvent,
        error: String,
    ) {
        val playerUuid = runCatching {
            JsonParser
                .parseString(event.payload)
                .asJsonObject
                .getAsJsonObject("payload")
                .get("banned_uuid")
                .asString
        }.getOrDefault("unknown")
        localBanStore.markSyncFailed(event.id, error)
        logger.log(
            Level.SEVERE,
            "Ban synchronization permanently failed for event ${event.id}, player $playerUuid: $error",
        )
    }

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

    private fun JsonObject.requiredString(name: String): String? =
        get(name)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString

    private fun JsonElement?.nonNegativeLong(): Long? {
        if (this == null || !isJsonPrimitive || !asJsonPrimitive.isNumber) return null
        return runCatching { asJsonPrimitive.asBigDecimal.longValueExact() }
            .getOrNull()
            ?.takeIf { it >= 0 }
    }

    private companion object {
        const val EVENT_TYPE = "ban.create"
        const val UNBAN_EVENT_TYPE = "ban.unban"
    }
}
