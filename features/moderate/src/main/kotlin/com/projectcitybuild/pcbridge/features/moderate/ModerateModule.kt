package com.projectcitybuild.pcbridge.features.moderate

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.PCBHttp
import com.projectcitybuild.pcbridge.features.moderate.domain.services.InventoryViews
import com.projectcitybuild.pcbridge.features.moderate.hooks.commands.InventoryCommand
import com.projectcitybuild.pcbridge.features.moderate.hooks.commands.KickCommand
import com.projectcitybuild.pcbridge.features.moderate.hooks.commands.MuteCommands
import com.projectcitybuild.pcbridge.features.moderate.hooks.commands.SeenCommand
import com.projectcitybuild.pcbridge.features.moderate.hooks.listeners.MutedPlayerListener
import com.projectcitybuild.pcbridge.runtime.features.paperFeature
import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownAction
import org.bukkit.plugin.java.JavaPlugin
import org.koin.core.module.dsl.factoryOf
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.bind
import org.koin.dsl.module

val moderateModule =
    module {
        paperFeature("moderate") {
            commands(
                get<KickCommand>(),
                get<SeenCommand>(),
                get<InventoryCommand>(),
                *get<MuteCommands>().commands().toTypedArray(),
            )
            listeners(get<MutedPlayerListener>(), get<InventoryViews>())
        }

        factoryOf(::KickCommand)
        singleOf(::InventoryViews) bind ShutdownAction::class
        factory { InventoryCommand(plugin = get<JavaPlugin>(), server = get(), inventoryViews = get()) }
        factory {
            SeenCommand(
                plugin = get<JavaPlugin>(),
                server = get(),
                playerLookup = get(),
                playerHttpService = get<PCBHttp>().players,
                dateTimeFormatter = get(),
                time = get(),
            )
        }
        factory {
            MuteCommands(
                plugin = get<JavaPlugin>(),
                server = get(),
                playerLookup = get(),
                playerHttpService = get<PCBHttp>().players,
                session = get(),
            )
        }
        factory { MutedPlayerListener(session = get(), logger = get<JavaPlugin>().logger) }
    }
