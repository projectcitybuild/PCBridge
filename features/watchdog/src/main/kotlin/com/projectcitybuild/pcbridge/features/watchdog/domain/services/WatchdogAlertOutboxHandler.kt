package com.projectcitybuild.pcbridge.features.watchdog.domain.services

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParserError
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxDelivery
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxEventHandler
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.StoreSecurityAlertRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.ServerAlertHttpService
import kotlinx.coroutines.CancellationException
import retrofit2.HttpException
import java.io.IOException
import java.util.logging.Level
import java.util.logging.Logger

class WatchdogAlertOutboxHandler(
    private val alertHttpService: ServerAlertHttpService,
    private val logger: Logger,
) : OutboxEventHandler {
    override val eventType = ALERT_TYPE
    override val eventTypes = setOf(ALERT_TYPE, CONNECTION_ALERT_TYPE)
    override val supportedPayloadVersions = setOf(1)

    override suspend fun deliver(event: OutboxEvent): OutboxDelivery {
        val alertName = alertName(event.eventType)
        if (alertName == null || !hasValidPayload(event)) {
            return OutboxDelivery.PermanentFailure(
                if (alertName == null) "Stored watchdog alert is invalid" else "Stored $alertName is invalid",
            )
        }
        val request = try {
            Gson().fromJson(event.payload, StoreSecurityAlertRequest::class.java)
        } catch (_: JsonParseException) {
            return OutboxDelivery.PermanentFailure("Stored $alertName is invalid")
        }
        return try {
            alertHttpService.createAlert(request)
            OutboxDelivery.Delivered
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: ResponseParserError) {
            OutboxDelivery.PermanentFailure(failure.message ?: "Alerts API rejected the event")
        } catch (_: IOException) {
            OutboxDelivery.Retryable("Network failure while delivering $alertName")
        } catch (failure: HttpException) {
            val code = failure.code()
            if (code == 408 || code == 429 || code >= 500) {
                OutboxDelivery.Retryable("HTTP $code while delivering $alertName")
            } else {
                OutboxDelivery.PermanentFailure("HTTP $code while delivering $alertName")
            }
        } catch (failure: Exception) {
            OutboxDelivery.Retryable(failure.message ?: failure.javaClass.simpleName)
        }
    }

    override suspend fun onPermanentFailure(
        event: OutboxEvent,
        error: String,
    ) {
        logger.log(Level.SEVERE, "Watchdog alert delivery permanently failed for event ${event.id}: $error")
    }

    private fun hasValidPayload(event: OutboxEvent): Boolean = try {
        val payload = JsonParser.parseString(event.payload)
        if (!payload.isJsonObject) {
            false
        } else {
            val expectedDetector = when (event.eventType) {
                ALERT_TYPE -> DETECTOR
                CONNECTION_ALERT_TYPE -> CONNECTION_DETECTOR
                else -> return false
            }
            val json = payload.asJsonObject
            json.string("event_id") == event.id.toString() &&
                json.string("type") == event.eventType &&
                json.string("detector") == expectedDetector &&
                json.string("severity") == "high" &&
                hasValidEvidence(json)
        }
    } catch (_: JsonParseException) {
        false
    } catch (_: IllegalStateException) {
        false
    }

    private fun hasValidEvidence(json: JsonObject): Boolean {
        val evidence = json.get("evidence")
            ?.takeIf { it.isJsonObject }
            ?.asJsonObject
            ?: return false

        return evidence.get("findings")?.isJsonArray == true
    }

    private fun JsonObject.string(name: String): String? = get(name)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString

    private fun alertName(eventType: String): String? = when (eventType) {
        ALERT_TYPE -> "inventory alert"
        CONNECTION_ALERT_TYPE -> "flagged connection alert"
        else -> null
    }

    private companion object {
        const val ALERT_TYPE = "inventory.invalid_item"
        const val DETECTOR = "watchdog.invalid_item"
        const val CONNECTION_ALERT_TYPE = "player.connection_flagged"
        const val CONNECTION_DETECTOR = "watchdog.connection_flagged"
    }
}
