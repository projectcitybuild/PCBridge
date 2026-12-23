package com.projectcitybuild.pcbridge.features.teleportation

import com.github.shynixn.mccoroutine.bukkit.minecraftDispatcher
import com.projectcitybuild.pcbridge.core.localconfig.LocalConfig
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.PCBHttp
import com.projectcitybuild.pcbridge.features.teleportation.domain.repositories.TeleportModeRepository
import com.projectcitybuild.pcbridge.features.teleportation.domain.services.FindRandomLocation
import com.projectcitybuild.pcbridge.features.teleportation.domain.services.TeleportRequestHandover
import com.projectcitybuild.pcbridge.features.teleportation.domain.services.TeleportRequestService
import com.projectcitybuild.pcbridge.features.teleportation.domain.services.TeleportService
import com.projectcitybuild.pcbridge.features.teleportation.domain.validation.TeleportValidator
import com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.TeleportAcceptCommand
import com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.TeleportAllCommand
import com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.TeleportBackCommand
import com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.TeleportCancelCommand
import com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.TeleportCommand
import com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.TeleportDenyCommand
import com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.TeleportHereCommand
import com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.TeleportLegacyCommands
import com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.TeleportModeCommand
import com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.TeleportPosCommand
import com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.TeleportRandomCommand
import com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.TeleportSendCommand
import com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.TeleportToCommand
import com.projectcitybuild.pcbridge.features.teleportation.hooks.listeners.DeathLocationListener
import com.projectcitybuild.pcbridge.features.teleportation.hooks.listeners.TeleportRequestListener
import com.projectcitybuild.pcbridge.runtime.features.paperFeature
import com.projectcitybuild.pcbridge.runtime.lifecycle.EngineStateHandover
import org.bukkit.plugin.java.JavaPlugin
import org.koin.core.module.dsl.factoryOf
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.bind
import org.koin.dsl.module

val teleportationModule =
    module {
        paperFeature("teleportation") {
            val teleportationEnabled = get<LocalConfig>().get().teleportationEnabled
            if (teleportationEnabled) {
                commands(
                    get<TeleportCommand>(),
                    *get<TeleportLegacyCommands>().commands().toTypedArray(),
                )
                listeners(
                    get<TeleportRequestListener>(),
                    get<DeathLocationListener>(),
                )
            } else {
                commands(
                    *get<TeleportLegacyCommands>()
                        .commands(includeTeleportationCommands = false)
                        .toTypedArray(),
                )
            }
        }

        factoryOf(::TeleportLegacyCommands)
        factoryOf(::TeleportCommand)
        factoryOf(::TeleportToCommand)
        factoryOf(::TeleportHereCommand)
        factoryOf(::TeleportSendCommand)
        factoryOf(::TeleportAllCommand)
        factoryOf(::TeleportPosCommand)
        factoryOf(::TeleportRandomCommand)
        factoryOf(::TeleportBackCommand)
        factoryOf(::TeleportAcceptCommand)
        factoryOf(::TeleportDenyCommand)
        factoryOf(::TeleportCancelCommand)
        factoryOf(::TeleportModeCommand)
        factory {
            TeleportModeRepository(
                playerHttpService = get<PCBHttp>().players,
                session = get(),
            )
        }
        singleOf(::TeleportService)
        single { TeleportRequestService() }
        single {
            TeleportRequestHandover(
                requestService = get(),
                teleportService = get(),
                server = get(),
                minecraftDispatcher = { get<JavaPlugin>().minecraftDispatcher },
            )
        } bind EngineStateHandover::class
        factoryOf(::TeleportValidator)
        factoryOf(::TeleportRequestListener)
        factoryOf(::DeathLocationListener)
        factory { FindRandomLocation(constraintProvider = get()) }
    }
