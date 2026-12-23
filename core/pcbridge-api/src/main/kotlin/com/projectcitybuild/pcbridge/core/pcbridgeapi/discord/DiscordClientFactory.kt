package com.projectcitybuild.pcbridge.core.pcbridgeapi.discord

import com.projectcitybuild.pcbridge.core.http.logging.StructuredLoggingInterceptor
import com.projectcitybuild.pcbridge.core.http.logging.toRedactedString
import io.opentelemetry.api.OpenTelemetry
import io.opentelemetry.api.common.AttributeKey
import io.opentelemetry.api.common.AttributesBuilder
import io.opentelemetry.context.Context
import io.opentelemetry.instrumentation.api.instrumenter.AttributesExtractor
import io.opentelemetry.instrumentation.okhttp.v3_0.OkHttpTelemetry
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

internal class DiscordClientFactory(
    private val logger: StructuredLoggingInterceptor?,
    private val openTelemetry: OpenTelemetry,
    private val baseUrl: String = "https://discord.com/api/",
    // The client that this factory makes shares the threads and connections of
    // this client.
    private val baseClient: OkHttpClient = OkHttpClient(),
) {
    fun build(): Retrofit = Retrofit.Builder()
        .baseUrl(baseUrl)
        .addConverterFactory(GsonConverterFactory.create())
        .callFactory(makeTracedClient())
        .build()

    private fun makeTracedClient() = OkHttpTelemetry
        .builder(openTelemetry)
        .addAttributesExtractor(RedactedUrlExtractor)
        .build()
        .newCallFactory(makeClient())

    private fun makeClient(): OkHttpClient {
        return baseClient.newBuilder().run {
            if (logger != null) {
                addInterceptor(logger)
            }
            build()
        }
    }
}

/**
 * Replaces the URL that the OkHttp instrumentation records, because it contains
 * the webhook token.
 */
private object RedactedUrlExtractor : AttributesExtractor<Interceptor.Chain, Response> {
    private val urlFull = AttributeKey.stringKey("url.full")

    override fun onStart(
        attributes: AttributesBuilder,
        parentContext: Context,
        request: Interceptor.Chain,
    ) {
        attributes.put(urlFull, request.request().url.toRedactedString())
    }

    override fun onEnd(
        attributes: AttributesBuilder,
        context: Context,
        request: Interceptor.Chain,
        response: Response?,
        error: Throwable?,
    ) = Unit
}
