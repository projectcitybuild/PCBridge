package com.projectcitybuild.pcbridge.features.audit.domain.services

import com.google.gson.Gson
import com.google.gson.JsonParser
import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParserError
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxDelivery
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxEventHandler
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.StoreItemContentAuditRequest
import kotlinx.coroutines.CancellationException
import okhttp3.Headers
import retrofit2.HttpException
import java.io.IOException
import java.time.Clock
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toKotlinDuration
import java.time.Duration as JavaDuration

class ItemTextAuditOutboxHandler(
    private val send: suspend (StoreItemContentAuditRequest) -> Unit,
    private val clock: Clock = Clock.systemUTC(),
) : OutboxEventHandler {
    override val eventType = EVENT_TYPE

    override suspend fun deliver(event: OutboxEvent): OutboxDelivery {
        val auditEvent = parseEvent(event)
            ?: return OutboxDelivery.PermanentFailure("Stored item text audit event is invalid")

        return try {
            send(auditEvent)
            OutboxDelivery.Delivered
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: ResponseParserError) {
            OutboxDelivery.PermanentFailure(failure.message ?: "Item text audit API rejected the event")
        } catch (_: IOException) {
            OutboxDelivery.Retryable("Network failure while synchronizing item text audit")
        } catch (failure: HttpException) {
            val code = failure.code()
            if (code == 408 || code == 429 || code >= 500) {
                OutboxDelivery.Retryable(
                    error = "HTTP $code while synchronizing item text audit",
                    retryAfter = failure.response()?.headers()?.retryAfter(clock),
                )
            } else {
                OutboxDelivery.PermanentFailure("HTTP $code while synchronizing item text audit")
            }
        } catch (failure: Exception) {
            OutboxDelivery.Retryable(failure.message ?: failure.javaClass.simpleName)
        }
    }

    private fun parseEvent(event: OutboxEvent): StoreItemContentAuditRequest? {
        val json = runCatching { JsonParser.parseString(event.payload) }
            .getOrNull()
            ?.takeIf { it.isJsonObject }
            ?.asJsonObject
            ?: return null

        val eventId = json.stringField("event_id") ?: return null
        val occurredAt = json.stringField("occurred_at") ?: return null
        val player = json.get("player")?.takeIf { it.isJsonObject }?.asJsonObject ?: return null
        val playerUUID = player.stringField("uuid") ?: return null
        val playerName = player.stringField("name") ?: return null
        val contentType = json.stringField("content_type") ?: return null
        json.stringField("content") ?: return null
        if (!json.get("metadata")?.isJsonObject.orFalse()) return null

        if (runCatching { UUID.fromString(eventId) }.getOrNull() != event.id ||
            runCatching { java.time.Instant.parse(occurredAt) }.isFailure ||
            !occurredAt.endsWith("Z") ||
            runCatching { UUID.fromString(playerUUID) }.isFailure ||
            playerName.isBlank() ||
            contentType !in CONTENT_TYPES
        ) {
            return null
        }

        return runCatching {
            Gson().fromJson(json, StoreItemContentAuditRequest::class.java)
        }.getOrNull()
    }

    private fun com.google.gson.JsonObject.stringField(name: String): String? = get(name)
        ?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }
        ?.asString

    private fun Boolean?.orFalse() = this == true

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
        const val EVENT_TYPE = "item.text.audit"
        val CONTENT_TYPES = setOf("sign", "book", "item_rename")
    }
}
