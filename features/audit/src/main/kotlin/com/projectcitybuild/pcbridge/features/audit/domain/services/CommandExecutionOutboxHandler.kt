package com.projectcitybuild.pcbridge.features.audit.domain.services

import com.google.gson.Gson
import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParserError
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxDelivery
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxEventHandler
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftCommandExecutionAuditStoreRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftCommandExecutionAuditStoreRequestEventsInner
import kotlinx.coroutines.CancellationException
import okhttp3.Headers
import retrofit2.HttpException
import java.io.IOException
import java.time.Clock
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toKotlinDuration
import java.time.Duration as JavaDuration

class CommandExecutionOutboxHandler(
    private val sendBatch: suspend (MinecraftCommandExecutionAuditStoreRequest) -> Unit,
    private val clock: Clock = Clock.systemUTC(),
) : OutboxEventHandler {
    override val eventType = EVENT_TYPE
    override val supportedPayloadVersions = setOf(1)

    override suspend fun deliver(event: OutboxEvent): OutboxDelivery {
        val commandEvent = parseEvent(event)
            ?: return OutboxDelivery.PermanentFailure("Stored command execution event is invalid")

        return try {
            sendBatch(MinecraftCommandExecutionAuditStoreRequest(listOf(commandEvent)))
            OutboxDelivery.Delivered
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: ResponseParserError) {
            OutboxDelivery.PermanentFailure(failure.message ?: "Command execution API rejected the event")
        } catch (_: IOException) {
            OutboxDelivery.Retryable("Network failure while synchronizing command execution")
        } catch (failure: HttpException) {
            val code = failure.code()
            if (code == 408 || code == 429 || code >= 500) {
                OutboxDelivery.Retryable(
                    error = "HTTP $code while synchronizing command execution",
                    retryAfter = failure.response()?.headers()?.retryAfter(clock),
                )
            } else {
                OutboxDelivery.PermanentFailure("HTTP $code while synchronizing command execution")
            }
        } catch (failure: Exception) {
            OutboxDelivery.Retryable(failure.message ?: failure.javaClass.simpleName)
        }
    }

    private fun parseEvent(event: OutboxEvent): MinecraftCommandExecutionAuditStoreRequestEventsInner? {
        val commandEvent = try {
            Gson().fromJson(event.payload, MinecraftCommandExecutionAuditStoreRequestEventsInner::class.java)
        } catch (_: Exception) {
            return null
        } ?: return null

        return commandEvent.takeIf { it.id == event.id }
    }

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
        const val EVENT_TYPE = "command.execution"
    }
}
