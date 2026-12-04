package com.projectcitybuild.pcbridge.core.localconfig

import com.google.gson.FieldNamingPolicy
import com.google.gson.GsonBuilder
import com.google.gson.InstanceCreator
import com.google.gson.reflect.TypeToken
import com.projectcitybuild.pcbridge.core.filestorage.JsonFileStorage
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

class LocalConfigKeyValuesTest {
    @TempDir
    lateinit var tempDirectory: Path

    @Test
    fun `default config provides usable local development settings`() {
        val config = LocalConfigKeyValues.default()

        assertEquals(Environment.DEV, config.environment)
        assertEquals("pcbridge_local", config.api.token)
        assertEquals("http://api.localhost/", config.api.baseUrl)
        assertEquals(LocalConfigKeyValues.Api.LogLevel.Trace, config.api.logLevel)
        assertEquals("127.0.0.1", config.webServer.host)
        assertEquals(8080, config.webServer.port)
        assertEquals("REPLACE_WITH_A_RANDOM_SECRET", config.webServer.token)
        assertEquals("", config.observability.sentryDsn)
        assertEquals(1.0, config.observability.traceSampleRate)
        assertEquals("", config.discord.contentAlertWebhook)
        assertEquals("", config.discord.botToken)
        assertEquals("", config.discord.channels.chat)
        assertEquals(listOf("info", "warn", "error"), config.discord.console.levels)
        assertEquals(1.5, config.discord.console.refreshRateSeconds)
        assertFalse(config.teleportationEnabled)
        assertFalse(config.votifier.enabled)
        assertEquals("0.0.0.0", config.votifier.host)
        assertEquals(8192, config.votifier.port)
        assertEquals("REPLACE_WITH_A_RANDOM_SECRET", config.votifier.token)
    }

    @Test
    fun `existing config files without votifier settings keep the listener disabled`() {
        val gson = GsonBuilder()
            .setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES)
            .create()

        val oldConfig = gson
            .toJsonTree(LocalConfigKeyValues.default())
            .asJsonObject
            .apply { remove("votifier") }
        val configFile = tempDirectory.resolve("config.json").toFile()
        configFile.writeText(gson.toJson(oldConfig))

        val storage =
            JsonFileStorage(
                typeToken = object : TypeToken<LocalConfigKeyValues>() {},
                instanceCreator = InstanceCreator { LocalConfigKeyValues.default() },
            )
        val config = storage.readSync(configFile)!!

        assertFalse(config.votifier.enabled)
        assertEquals(8192, config.votifier.port)
    }

    @Test
    fun `existing discord config files use native bridge defaults`() {
        val gson = GsonBuilder()
            .setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES)
            .create()

        val oldConfig = gson
            .toJsonTree(LocalConfigKeyValues.default())
            .asJsonObject
            .apply {
                getAsJsonObject("discord").remove("bot_token")
                getAsJsonObject("discord").remove("channels")
                getAsJsonObject("discord").add(
                    "channels",
                    gson.toJsonTree(mapOf("global" to "123", "console" to "456")),
                )
                getAsJsonObject("discord").add(
                    "chat",
                    gson.toJsonTree(
                        mapOf(
                            "enabled" to false,
                            "minecraft_to_discord" to false,
                            "message_format" to "legacy",
                        ),
                    ),
                )
                getAsJsonObject("discord").add(
                    "player_events",
                    gson.toJsonTree(
                        mapOf(
                            "enabled" to false,
                            "join" to mapOf("enabled" to false, "avatar" to false, "message" to "legacy"),
                        ),
                    ),
                )
                getAsJsonObject("discord").getAsJsonObject("console").apply {
                    addProperty("enabled", false)
                    addProperty("use_code_blocks", false)
                    add("filters", gson.toJsonTree(mapOf("secret" to "hidden")))
                }
            }
        val configFile = tempDirectory.resolve("old-discord-config.json").toFile()
        configFile.writeText(gson.toJson(oldConfig))

        val storage =
            JsonFileStorage(
                typeToken = object : TypeToken<LocalConfigKeyValues>() {},
                instanceCreator = InstanceCreator { LocalConfigKeyValues.default() },
            )
        val config = storage.readSync(configFile)!!

        assertEquals("", config.discord.botToken)
        assertEquals("", config.discord.channels.chat)
        assertEquals("456", config.discord.channels.console)
        assertEquals(1.5, config.discord.console.refreshRateSeconds)
        assertEquals(listOf("info", "warn", "error"), config.discord.console.levels)
    }

    @Test
    fun `generated config includes votifier defaults`() {
        val gson = GsonBuilder()
            .setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES)
            .create()

        val votifier = gson.toJsonTree(LocalConfigKeyValues.default()).asJsonObject.getAsJsonObject("votifier")

        assertFalse(votifier.get("enabled").asBoolean)
        assertEquals("0.0.0.0", votifier.get("host").asString)
        assertEquals(8192, votifier.get("port").asInt)
        assertEquals("REPLACE_WITH_A_RANDOM_SECRET", votifier.get("token").asString)
    }

    @Test
    fun `generated discord config only includes configurable destinations and console settings`() {
        val gson = GsonBuilder()
            .setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES)
            .create()
        val discord = gson.toJsonTree(LocalConfigKeyValues.default()).asJsonObject.getAsJsonObject("discord")

        assertEquals(setOf("content_alert_webhook", "bot_token", "channels", "console"), discord.keySet())
        assertEquals(setOf("chat", "console"), discord.getAsJsonObject("channels").keySet())
        assertEquals(
            setOf("refresh_rate_seconds", "levels"),
            discord.getAsJsonObject("console").keySet(),
        )
    }

    @Test
    fun `environment serializes using its configured names`() {
        assertEquals("\"dev\"", Json.encodeToString(Environment.DEV))
        assertEquals("\"production\"", Json.encodeToString(Environment.PRODUCTION))
        assertEquals("\"e2e\"", Json.encodeToString(Environment.E2E))
        assertFalse(Environment.DEV.isProduction)
        assertTrue(Environment.PRODUCTION.isProduction)
        assertFalse(Environment.PRODUCTION.isE2e)
        assertTrue(Environment.E2E.isE2e)
    }

    @Test
    fun `all log levels except None are considered enabled`() {
        assertFalse(LocalConfigKeyValues.Api.LogLevel.None.enabled)
        assertTrue(LocalConfigKeyValues.Api.LogLevel.Trace.enabled)
        assertTrue(LocalConfigKeyValues.Api.LogLevel.Debug.enabled)
        assertTrue(LocalConfigKeyValues.Api.LogLevel.Info.enabled)
    }
}
