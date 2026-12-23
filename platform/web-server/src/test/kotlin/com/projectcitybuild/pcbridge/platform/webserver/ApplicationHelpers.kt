package com.projectcitybuild.pcbridge.platform.webserver

import com.google.gson.JsonElement
import com.projectcitybuild.pcbridge.platform.webserver.data.WebhookEvent
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication

internal fun testEnvironment(
    webhookRoutes: List<WebhookRoute>,
    webhookDelegate: WebhookDelegate,
    test: suspend ApplicationTestBuilder.(TestEnv) -> Unit,
) = testApplication {
    application {
        configureContentNegotiation()
        configureAuthentication(authToken = "token")
        configureRouting(webhookRoutes, webhookDelegate)
    }
    test(TestEnv())
}

internal data class FakeEvent(
    val name: String,
) : WebhookEvent

internal class FakeRoute(
    override val path: String,
) : WebhookRoute {
    override fun parse(body: JsonElement) = FakeEvent(body.asJsonObject.get("name").asString)
}

internal class TestEnv {
    val validToken = "token"
}
