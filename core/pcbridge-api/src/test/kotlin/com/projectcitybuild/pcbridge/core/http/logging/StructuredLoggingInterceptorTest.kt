package com.projectcitybuild.pcbridge.core.http.logging

import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.io.IOException

class StructuredLoggingInterceptorTest {
    @Test
    fun `intercept should log request and response while preserving response body`() {
        val logged = mutableListOf<Map<String, Any?>>()
        val interceptor = StructuredLoggingInterceptor(logged::add)
        val request = Request.Builder()
            .url("https://api.example.test/items")
            .post("request body".toRequestBody("text/plain".toMediaType()))
            .build()
        val response = Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(201)
            .message("Created")
            .body("response body".toResponseBody())
            .build()

        val chain = mock<Interceptor.Chain>()
        whenever(chain.request()).thenReturn(request)
        whenever(chain.proceed(request)).thenReturn(response)

        val result = interceptor.intercept(chain)

        assertSame(response, result)
        assertEquals("response body", result.body?.string())
        assertEquals(1, logged.size)
        assertEquals("http", logged.single()["type"])
        assertEquals("POST", logged.single()["method"])
        assertEquals(request.url.toString(), logged.single()["url"])
        assertEquals(201, logged.single()["status"])
        assertEquals("request body", logged.single()["request"])
        assertEquals("response body", logged.single()["response"])
    }

    @Test
    fun `intercept redacts registration request bodies`() {
        val logged = mutableListOf<Map<String, Any?>>()
        val interceptor = StructuredLoggingInterceptor(logged::add)
        val request = Request.Builder()
            .url("https://api.example.test/v3/server/register")
            .put("uuid=example&code=123456".toRequestBody())
            .build()
        val response = Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body("{}".toResponseBody())
            .build()

        val chain = mock<Interceptor.Chain>()
        whenever(chain.request()).thenReturn(request)
        whenever(chain.proceed(request)).thenReturn(response)

        interceptor.intercept(chain)

        assertEquals("[redacted]", logged.single()["request"])
    }

    @Test
    fun `intercept redacts vote request bodies`() {
        val logged = mutableListOf<Map<String, Any?>>()
        val interceptor = StructuredLoggingInterceptor(logged::add)
        val request = Request.Builder()
            .url("https://api.example.test/v3/server/votes")
            .post("""{"username":"ExamplePlayer","address":"203.0.113.10"}""".toRequestBody())
            .build()
        val response = Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(201)
            .message("Created")
            .body("{}".toResponseBody())
            .build()

        val chain = mock<Interceptor.Chain>()
        whenever(chain.request()).thenReturn(request)
        whenever(chain.proceed(request)).thenReturn(response)

        interceptor.intercept(chain)

        assertEquals("[redacted]", logged.single()["request"])
    }

    @Test
    fun `intercept redacts both bodies of requests for the data of a player`() = listOf(
        "/v3/server/connection/authorize",
        "/v3/server/players/state",
    ).forEach { path ->
        val body = """{"account":{"email":"player@example.test"}}"""

        val (logged, response) = intercept(
            path = path,
            requestBody = """{"uuid":"example","ip":"203.0.113.10"}""",
            responseBody = body,
        )

        assertEquals("[redacted]", logged["request"])
        assertEquals("[redacted]", logged["response"])
        assertEquals(body, response.body?.string())
    }

    @Test
    fun `intercept redacts sensitive JSON fields at all levels`() {
        val responseBody = """{"data":[{"name":"Home","player":{"account":{"id":1,"email":"player@example.test"}}}]}"""

        val (logged, response) = intercept(
            path = "/v3/builds",
            requestBody = """{"ip":"203.0.113.10","command":"op","token":null}""",
            responseBody = responseBody,
        )

        assertEquals("""{"ip":"[redacted]","command":"op","token":null}""", logged["request"])
        assertEquals(
            """{"data":[{"name":"Home","player":{"account":{"id":1,"email":"[redacted]"}}}]}""",
            logged["response"],
        )
        assertEquals(responseBody, response.body?.string())
    }

    @Test
    fun `intercept omits JSON that it cannot read`() {
        val (logged, _) = intercept(
            path = "/v3/builds",
            requestBody = "",
            responseBody = """[{"email":"player@example.test"},""",
        )

        assertEquals("[JSON that could not be read]", logged["response"])
    }

    private fun intercept(
        path: String,
        requestBody: String,
        responseBody: String,
    ): Pair<Map<String, Any?>, Response> {
        val logged = mutableListOf<Map<String, Any?>>()
        val request = Request.Builder()
            .url("https://api.example.test$path")
            .post(requestBody.toRequestBody())
            .build()
        val chain = mock<Interceptor.Chain>()
        whenever(chain.request()).thenReturn(request)
        whenever(chain.proceed(request)).thenReturn(
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(responseBody.toResponseBody())
                .build(),
        )

        val response = StructuredLoggingInterceptor(logged::add).intercept(chain)

        return logged.single() to response
    }

    @Test
    fun `intercept should log and rethrow request failures`() {
        val logged = mutableListOf<Map<String, Any?>>()
        val interceptor = StructuredLoggingInterceptor(logged::add)
        val request = Request.Builder().url("https://api.example.test/items").build()
        val failure = IOException("connection failed")

        val chain = mock<Interceptor.Chain>()
        whenever(chain.request()).thenReturn(request)
        whenever(chain.proceed(request)).thenThrow(failure)

        val thrown = assertThrows(IOException::class.java) {
            interceptor.intercept(chain)
        }

        assertSame(failure, thrown)
        assertEquals("http_error", logged.single()["type"])
        assertEquals("connection failed", logged.single()["error"])
    }

    @Test
    fun `a failed webhook request does not log the token`() {
        val logged = mutableListOf<Map<String, Any?>>()
        val request = Request.Builder().url("https://discord.example.test/api/webhooks/123%2Fsecret-token").build()
        val chain = mock<Interceptor.Chain>()
        whenever(chain.request()).thenReturn(request)
        whenever(chain.proceed(request)).thenThrow(IOException("connection failed"))

        assertThrows(IOException::class.java) {
            StructuredLoggingInterceptor(logged::add).intercept(chain)
        }

        assertEquals("https://discord.example.test/api/webhooks/[redacted]", logged.single()["url"])
    }
}
