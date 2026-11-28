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
    fun `environment serializes using its configured names`() {
        assertEquals("\"dev\"", Json.encodeToString(Environment.DEV))
        assertEquals("\"production\"", Json.encodeToString(Environment.PRODUCTION))
        assertFalse(Environment.DEV.isProduction)
        assertTrue(Environment.PRODUCTION.isProduction)
    }

    @Test
    fun `all log levels except None are considered enabled`() {
        assertFalse(LocalConfigKeyValues.Api.LogLevel.None.enabled)
        assertTrue(LocalConfigKeyValues.Api.LogLevel.Trace.enabled)
        assertTrue(LocalConfigKeyValues.Api.LogLevel.Debug.enabled)
        assertTrue(LocalConfigKeyValues.Api.LogLevel.Info.enabled)
    }
}
