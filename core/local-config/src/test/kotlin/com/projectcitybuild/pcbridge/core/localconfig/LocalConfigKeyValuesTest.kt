package com.projectcitybuild.pcbridge.core.localconfig

import com.google.gson.FieldNamingPolicy
import com.google.gson.GsonBuilder
import com.google.gson.InstanceCreator
import com.google.gson.reflect.TypeToken
import com.projectcitybuild.pcbridge.core.filestorage.JsonFileStorage
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

class LocalConfigKeyValuesTest {
    @TempDir
    lateinit var tempDirectory: Path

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
    fun `each environment is recognised in lowercase and in uppercase`() {
        val storage = JsonFileStorage(
            typeToken = object : TypeToken<LocalConfigKeyValues>() {},
            instanceCreator = InstanceCreator { LocalConfigKeyValues.default() },
        )
        val configFile = tempDirectory.resolve("environment.json").toFile()

        mapOf(
            "dev" to Environment.DEV,
            "production" to Environment.PRODUCTION,
            "e2e" to Environment.E2E,
        ).forEach { (name, environment) ->
            listOf(name, name.uppercase()).forEach { text ->
                configFile.writeText("""{"environment":"$text"}""")

                assertEquals(environment, storage.readSync(configFile)!!.environment, text)
            }
        }
    }
}
