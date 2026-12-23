package com.projectcitybuild.pcbridge.core.pcbridgeapi.discord

import com.projectcitybuild.pcbridge.core.http.logging.StructuredLoggingInterceptor
import com.projectcitybuild.pcbridge.core.pcbridgeapi.discord.services.DiscordHttpService
import io.opentelemetry.api.OpenTelemetry
import io.opentelemetry.api.trace.TracerProvider
import io.opentelemetry.context.propagation.ContextPropagators
import io.opentelemetry.sdk.common.CompletableResultCode
import io.opentelemetry.sdk.trace.SdkTracerProvider
import io.opentelemetry.sdk.trace.data.SpanData
import io.opentelemetry.sdk.trace.export.SimpleSpanProcessor
import io.opentelemetry.sdk.trace.export.SpanExporter
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.concurrent.CopyOnWriteArrayList

class DiscordWebhookRedactionTest {
    private val spans = CopyOnWriteArrayList<SpanData>()
    private val logs = mutableListOf<Map<String, Any?>>()

    @Test
    fun `webhook token is sent to Discord but not to logs or traces`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(204))
            val service = DiscordHttpService(
                DiscordClientFactory(
                    logger = StructuredLoggingInterceptor(logs::add),
                    openTelemetry = openTelemetry(),
                    baseUrl = server.url("/api/").toString(),
                ).build(),
            )

            service.executeWebhook("123/secret-token", embeds = emptyList())

            assertTrue("secret-token" in server.takeRequest().path.orEmpty())
            val redacted = server.url("/api/webhooks/").toString() + "[redacted]"
            assertEquals(redacted, logs.single()["url"])
            assertFalse("secret-token" in logs.toString(), logs.toString())
            assertEquals(
                redacted,
                spans.single().attributes.asMap().entries.single { it.key.key == "url.full" }.value,
            )
            assertFalse("secret-token" in spans.toString(), spans.toString())
        }
    }

    private fun openTelemetry(): OpenTelemetry {
        val exporter = object : SpanExporter {
            override fun export(exported: Collection<SpanData>): CompletableResultCode {
                spans += exported
                return CompletableResultCode.ofSuccess()
            }

            override fun flush(): CompletableResultCode = CompletableResultCode.ofSuccess()

            override fun shutdown(): CompletableResultCode = CompletableResultCode.ofSuccess()
        }
        val provider = SdkTracerProvider.builder()
            .addSpanProcessor(SimpleSpanProcessor.create(exporter))
            .build()
        return object : OpenTelemetry {
            override fun getTracerProvider(): TracerProvider = provider

            override fun getPropagators(): ContextPropagators = ContextPropagators.noop()
        }
    }
}
