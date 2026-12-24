package com.projectcitybuild.pcbridge.features.worlds

import com.github.shynixn.mccoroutine.bukkit.minecraftDispatcher
import com.google.gson.reflect.TypeToken
import com.projectcitybuild.pcbridge.core.filestorage.JsonFileStorage
import com.projectcitybuild.pcbridge.features.worlds.domain.data.SerializableWorldBorder
import com.projectcitybuild.pcbridge.features.worlds.domain.repositories.WorldBorderRepository
import com.projectcitybuild.pcbridge.features.worlds.domain.services.WorldBorderFillHandover
import com.projectcitybuild.pcbridge.features.worlds.domain.services.WorldBorderFillService
import com.projectcitybuild.pcbridge.features.worlds.domain.services.WorldBorderService
import com.projectcitybuild.pcbridge.features.worlds.hooks.commands.BorderClearCommand
import com.projectcitybuild.pcbridge.features.worlds.hooks.commands.BorderFillCommand
import com.projectcitybuild.pcbridge.features.worlds.hooks.commands.BorderSetCommand
import com.projectcitybuild.pcbridge.features.worlds.hooks.commands.WorldBorderCommand
import com.projectcitybuild.pcbridge.features.worlds.hooks.commands.WorldsCommand
import com.projectcitybuild.pcbridge.features.worlds.hooks.listeners.WorldBorderFillListener
import com.projectcitybuild.pcbridge.features.worlds.hooks.listeners.WorldBorderListener
import com.projectcitybuild.pcbridge.platform.paper.commands.PluginCommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.paper.lifecycle.EngineStateHandover
import com.projectcitybuild.pcbridge.runtime.features.paperFeature
import org.bukkit.plugin.java.JavaPlugin
import org.koin.core.module.dsl.factoryOf
import org.koin.dsl.bind
import org.koin.dsl.module

val worldsModule =
    module {
        paperFeature("worlds") {
            commands(get<WorldsCommand>())
            listeners(get<WorldBorderListener>(), get<WorldBorderFillListener>())
        }

        factoryOf(::WorldsCommand)
        single { WorldBorderFillService(worldBorderRepository = get(), server = get()) }
        single {
            WorldBorderFillHandover(
                fillService = get(),
                taskExecutor = PluginCommandTaskExecutor(get<JavaPlugin>()),
            )
        } bind EngineStateHandover::class
        single { BorderFillCommand(plugin = get(), fillService = get()) }
        factoryOf(::BorderSetCommand)
        factoryOf(::BorderClearCommand)
        factoryOf(::WorldBorderCommand)
        factoryOf(::WorldBorderListener)
        factoryOf(::WorldBorderFillListener)
        factory {
            WorldBorderService(
                server = get(),
                repository = get(),
                eventBroadcaster = get(),
                playerTeleporter = get(),
                minecraftDispatcher = get<JavaPlugin>().minecraftDispatcher,
            )
        }

        single {
            WorldBorderRepository(
                server = get(),
                fileStorage =
                    JsonFileStorage(
                        typeToken = object : TypeToken<SerializableWorldBorder>() {},
                    ),
            )
        }
    }
