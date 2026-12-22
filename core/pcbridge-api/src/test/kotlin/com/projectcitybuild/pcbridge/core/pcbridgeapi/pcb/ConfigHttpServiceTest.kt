package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb

import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParser
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.ConfigHttpService
import io.opentelemetry.api.OpenTelemetry
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ConfigHttpServiceTest {
    @Test
    fun `maps the generated config response to plugin config values`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .setBody(
                        """
                        {
                          "id": 1,
                          "config": {
                            "localization": {
                              "time_zone": "America/Vancouver",
                              "locale": "en-ca"
                            },
                            "server_links": {
                              "website": "https://projectcitybuild.com",
                              "custom": {}
                            },
                            "motd": null,
                            "watchdog": {
                              "item_integrity": {
                                "invalid_material": {"enabled": false},
                                "excessive_potion_effect": {"max_amplifier": 3}
                              }
                            },
                            "stat_collection_interval_seconds": 30
                          },
                          "version": 7,
                          "created_at": null,
                          "updated_at": null,
                          "deleted_at": null
                        }
                        """.trimIndent(),
                    ),
            )
            server.start()

            val retrofit = PCBClientFactory(
                authToken = "test-token",
                baseUrl = server.url("/").toString(),
                logger = null,
                openTelemetry = OpenTelemetry.noop(),
            ).build()

            val config = ConfigHttpService(retrofit, ResponseParser()).get()

            assertEquals(7, config.version)
            assertEquals("America/Vancouver", config.config.localization.timeZone)
            assertEquals("en-ca", config.config.localization.locale)
            assertEquals("https://projectcitybuild.com", config.config.serverLinks.website)
            assertEquals(30, config.config.statCollectionIntervalSeconds)

            val rules = config.config.watchdog.itemIntegrity
            assertEquals(false, rules.invalidMaterial.enabled)
            assertEquals("high", rules.invalidMaterial.severity)
            assertEquals(3, rules.excessivePotionEffect.maxAmplifier)
            assertEquals(8, rules.excessivePotionEffect.maxCustomEffects)

            // Values that PCB does not send have the default of the plugin.
            assertEquals("", config.config.motd)
            assertEquals(15, config.config.warps.itemsPerPage)
        }
    }
}
