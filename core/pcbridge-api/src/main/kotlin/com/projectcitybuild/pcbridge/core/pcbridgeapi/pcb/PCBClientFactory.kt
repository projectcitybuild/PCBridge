package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb

import com.google.gson.GsonBuilder
import com.projectcitybuild.pcbridge.core.http.logging.StructuredLoggingInterceptor
import io.opentelemetry.api.OpenTelemetry
import io.opentelemetry.instrumentation.okhttp.v3_0.OkHttpTelemetry
import okhttp3.Call
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

internal class PCBClientFactory(
    private val authToken: String,
    private val baseUrl: String,
    private val logger: StructuredLoggingInterceptor?,
    // Null if there must be no trace of the requests.
    private val openTelemetry: OpenTelemetry?,
    // The client that this factory makes shares the threads and connections of
    // this client.
    private val baseClient: OkHttpClient = OkHttpClient(),
) {
    // The generated models set the name of each field, and dates are strings.
    private val gson = GsonBuilder()
        // Alerts have a size limit. HTML escaping makes them larger than the
        // size that the watchdog calculates.
        .disableHtmlEscaping()
        .create()

    fun build(): Retrofit = Retrofit.Builder()
        .baseUrl(baseUrl)
        .addConverterFactory(GsonConverterFactory.create(gson))
        .callFactory(makeCallFactory())
        .build()

    private fun makeCallFactory(): Call.Factory {
        val client = makeAuthenticatedClient()
        if (openTelemetry == null) return client

        return OkHttpTelemetry
            .builder(openTelemetry)
            .build()
            .newCallFactory(client)
    }

    private fun makeAuthenticatedClient(): OkHttpClient {
        val clientFactory = baseClient
            .newBuilder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val request = chain.request()
                    .newBuilder()
                    .header("Authorization", "Bearer $authToken")
                    .header("Accept", "application/json")
                    .build()

                chain.proceed(request)
            }

        if (logger != null) {
            clientFactory.addInterceptor(logger)
        }
        return clientFactory.build()
    }
}
