package com.projectcitybuild.pcbridge.features.stats.domain

import com.google.gson.Gson
import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParserError
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxDelivery
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxEventHandler
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerKillStoreRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.StoreMinecraftPlayerWorldTimesRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.StoreMinecraftStatsRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.StatsHttpService
import kotlinx.coroutines.CancellationException
import okhttp3.Headers
import retrofit2.HttpException
import java.io.IOException
import java.time.Clock
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.logging.Level
import java.util.logging.Logger
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toKotlinDuration
import java.time.Duration as JavaDuration

class StatsOutboxHandler(
    private val statsHttpService: StatsHttpService,
    private val logger: Logger,
    private val clock: Clock = Clock.systemUTC(),
) : OutboxEventHandler {
    override val eventType = PLAYER_STATS_EVENT_TYPE
    override val eventTypes = SUPPORTED_EVENT_TYPES
    override val supportedPayloadVersions = setOf(1)

    override suspend fun deliver(event: OutboxEvent): OutboxDelivery {
        if (event.eventType !in SUPPORTED_EVENT_TYPES || !hasValidEnvelope(event)) {
            return OutboxDelivery.PermanentFailure("Stored stats event is invalid")
        }

        val send = try {
            event.toApiCall()
        } catch (_: JsonParseException) {
            return OutboxDelivery.PermanentFailure("Stored stats event is invalid")
        }

        return try {
            send()
            OutboxDelivery.Delivered
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: ResponseParserError) {
            OutboxDelivery.PermanentFailure(failure.message ?: "Stats API rejected the event")
        } catch (_: IOException) {
            OutboxDelivery.Retryable("Network failure while synchronizing stats")
        } catch (failure: HttpException) {
            val code = failure.code()
            if (code == 408 || code == 429 || code >= 500) {
                OutboxDelivery.Retryable(
                    error = "HTTP $code while synchronizing stats",
                    retryAfter = failure.response()?.headers()?.retryAfter(clock),
                )
            } else {
                OutboxDelivery.PermanentFailure("HTTP $code while synchronizing stats")
            }
        } catch (failure: Exception) {
            OutboxDelivery.Retryable(failure.message ?: failure.javaClass.simpleName)
        }
    }

    private fun OutboxEvent.toApiCall(): suspend () -> Unit = when (eventType) {
        PLAYER_STATS_EVENT_TYPE -> {
            val request = Gson().fromJson(payload, StoreMinecraftStatsRequest::class.java)
            suspend { statsHttpService.incrementStats(request) }
        }
        PLAYER_KILL_EVENT_TYPE -> {
            val request = Gson().fromJson(payload, MinecraftPlayerKillStoreRequest::class.java)
            suspend { statsHttpService.recordPlayerKill(request) }
        }
        WORLD_TIME_EVENT_TYPE -> {
            val request = Gson().fromJson(payload, StoreMinecraftPlayerWorldTimesRequest::class.java)
            suspend { statsHttpService.incrementWorldTimes(request) }
        }
        else -> error("Unsupported stats event type: $eventType")
    }

    override suspend fun onPermanentFailure(
        event: OutboxEvent,
        error: String,
    ) {
        logger.log(Level.SEVERE, "Stats synchronization permanently failed for event ${event.id}: $error")
    }

    private fun hasValidEnvelope(event: OutboxEvent): Boolean = try {
        val envelope = JsonParser.parseString(event.payload)
        if (envelope.isJsonObject) {
            val json = envelope.asJsonObject
            json.string("event_id") == event.id.toString() &&
                json.string("event_type") == event.eventType &&
                json.get("payload")?.isJsonObject == true
        } else {
            false
        }
    } catch (_: JsonParseException) {
        false
    } catch (_: IllegalStateException) {
        false
    }

    private fun com.google.gson.JsonObject.string(name: String): String? =
        get(name)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString

    private fun Headers.retryAfter(clock: Clock): Duration? {
        val value = get("Retry-After") ?: return null
        value.toLongOrNull()?.let { return it.coerceAtLeast(0).seconds }
        return runCatching {
            val retryAt = ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant()
            JavaDuration
                .between(clock.instant(), retryAt)
                .coerceAtLeast(JavaDuration.ZERO)
                .toKotlinDuration()
        }.getOrNull()
    }

    private companion object {
        const val PLAYER_STATS_EVENT_TYPE = "minecraft.player_stats"
        const val PLAYER_KILL_EVENT_TYPE = "minecraft.player_kill"
        const val WORLD_TIME_EVENT_TYPE = "minecraft.player_world_time"

        val SUPPORTED_EVENT_TYPES = setOf(
            PLAYER_STATS_EVENT_TYPE,
            PLAYER_KILL_EVENT_TYPE,
            WORLD_TIME_EVENT_TYPE,
        )
    }
}
