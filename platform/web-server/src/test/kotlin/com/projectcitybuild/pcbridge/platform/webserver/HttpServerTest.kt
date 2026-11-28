package com.projectcitybuild.pcbridge.platform.webserver

import com.projectcitybuild.pcbridge.platform.webserver.data.HttpServerConfig
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class HttpServerTest {
    @Test
    fun `start explains how to replace the default webhook token`() {
        val server =
            HttpServer(
                config =
                    HttpServerConfig(
                        host = "127.0.0.1",
                        port = 8080,
                        authToken = "REPLACE_WITH_A_RANDOM_SECRET",
                    ),
                webhookDelegate = WebhookDelegate {},
            )

        val failure = assertThrows(IllegalArgumentException::class.java) { server.start() }

        assertEquals(
            "web_server.token in config.json still uses the default placeholder. Replace it with a unique secret before starting the web server",
            failure.message,
        )
    }

    @Test
    fun `start explains how to configure a missing webhook token`() {
        val server =
            HttpServer(
                config =
                    HttpServerConfig(
                        host = "127.0.0.1",
                        port = 8080,
                        authToken = "",
                    ),
                webhookDelegate = WebhookDelegate {},
            )

        val failure = assertThrows(IllegalArgumentException::class.java) { server.start() }

        assertEquals(
            "Set web_server.token in config.json to a non-empty secret before starting the web server",
            failure.message,
        )
    }
}
