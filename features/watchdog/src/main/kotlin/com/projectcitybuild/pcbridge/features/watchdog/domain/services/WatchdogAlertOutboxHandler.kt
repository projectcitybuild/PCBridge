package com.projectcitybuild.pcbridge.features.watchdog.domain.services

import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParserError
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxDelivery
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxEventHandler
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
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
    override val supportedPayloadVersions = setOf(1)

    override suspend fun deliver(event: OutboxEvent): OutboxDelivery {
        if (event.eventType != ALERT_TYPE || !hasValidPayload(event)) {
            return OutboxDelivery.PermanentFailure("Stored inventory alert is invalid")
        }
        return try {
            alertHttpService.createAlert(event.payload)
            OutboxDelivery.Delivered
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: ResponseParserError) {
            OutboxDelivery.PermanentFailure(failure.message ?: "Alerts API rejected the event")
        } catch (_: IOException) {
            OutboxDelivery.Retryable("Network failure while delivering inventory alert")
        } catch (failure: HttpException) {
            val code = failure.code()
            if (code == 408 || code == 429 || code >= 500) {
                OutboxDelivery.Retryable("HTTP $code while delivering inventory alert")
            } else {
                OutboxDelivery.PermanentFailure("HTTP $code while delivering inventory alert")
            }
        } catch (failure: Exception) {
            OutboxDelivery.Retryable(failure.message ?: failure.javaClass.simpleName)
        }
    }

    override suspend fun onPermanentFailure(
        event: OutboxEvent,
        error: String,
    ) {
        logger.log(Level.SEVERE, "Inventory alert delivery permanently failed for event ${event.id}: $error")
    }

    private fun hasValidPayload(event: OutboxEvent): Boolean = try {
        val payload = JsonParser.parseString(event.payload)
        if (!payload.isJsonObject) {
            false
        } else {
            val json = payload.asJsonObject
            json.string("event_id") == event.id.toString() &&
                json.string("type") == ALERT_TYPE &&
                json.string("detector") == DETECTOR &&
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

    private companion object {
        const val ALERT_TYPE = "inventory.invalid_item"
        const val DETECTOR = "watchdog.invalid_item"
    }
}
