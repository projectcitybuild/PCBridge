package com.projectcitybuild.pcbridge.platform.webserver

import io.ktor.client.request.bearerAuth
import io.ktor.client.request.post
import io.ktor.http.HttpStatusCode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify

class WebhookAuthenticationTest {
    private val webhookDelegate = mock<WebhookDelegate>()

    private val routes = listOf(
        "events/player/sync",
        "events/ban/uuid",
        "events/ban/ip",
        "events/config",
        "events/warps/sync",
        "events/mail/received",
    )

    @Test
    fun `each route refuses a request without the correct token`() = testEnvironment(webhookDelegate) { env ->
        routes.forEach { route ->
            val withoutToken = client.post(route)
            val wrongToken = client.post(route) { bearerAuth("wrong") }
            val emptyToken = client.post(route) { bearerAuth("") }
            val correctToken = client.post(route) { bearerAuth(env.validToken) }

            assertEquals(HttpStatusCode.Unauthorized, withoutToken.status, route)
            assertEquals(HttpStatusCode.Unauthorized, wrongToken.status, route)
            assertNotEquals(HttpStatusCode.OK, emptyToken.status, route)
            // The route exists, thus the results above come from the authentication.
            assertNotEquals(HttpStatusCode.Unauthorized, correctToken.status, route)
            assertNotEquals(HttpStatusCode.NotFound, correctToken.status, route)
        }
        verify(webhookDelegate, never()).handle(any())
    }
}
