package com.projectcitybuild.pcbridge.features.teleportation

import com.github.shynixn.mccoroutine.bukkit.minecraftDispatcher
import com.projectcitybuild.pcbridge.core.localconfig.LocalConfig
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxEventHandler
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.PCBHttp
import com.projectcitybuild.pcbridge.features.teleportation.domain.repositories.TeleportModeRepository
import com.projectcitybuild.pcbridge.features.teleportation.domain.services.FindRandomLocation
import com.projectcitybuild.pcbridge.features.teleportation.domain.services.TeleportHistoryOutbox
import com.projectcitybuild.pcbridge.features.teleportation.domain.services.TeleportHistoryOutboxHandler
import com.projectcitybuild.pcbridge.features.teleportation.domain.services.TeleportHistoryService
import com.projectcitybuild.pcbridge.features.teleportation.domain.services.TeleportRequestHandover
import com.projectcitybuild.pcbridge.features.teleportation.domain.services.TeleportRequestService
import com.projectcitybuild.pcbridge.features.teleportation.domain.services.TeleportService
import com.projectcitybuild.pcbridge.features.teleportation.domain.storage.TeleportHistoryStorage
import com.projectcitybuild.pcbridge.features.teleportation.domain.validation.TeleportValidator
import com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.TeleportAcceptCommand
import com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.TeleportAllCommand
import com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.TeleportBackCommand
import com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.TeleportCancelCommand
import com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.TeleportCommand
import com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.TeleportDenyCommand
import com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.TeleportHereCommand
import com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.TeleportHistoryCommand
import com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.TeleportHistoryGoCommand
import com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.TeleportLegacyCommands
import com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.TeleportModeCommand
import com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.TeleportPosCommand
import com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.TeleportRandomCommand
import com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.TeleportSendCommand
import com.projectcitybuild.pcbridge.features.teleportation.hooks.commands.TeleportToCommand
import com.projectcitybuild.pcbridge.features.teleportation.hooks.listeners.DeathLocationListener
import com.projectcitybuild.pcbridge.features.teleportation.hooks.listeners.TeleportRequestListener
import com.projectcitybuild.pcbridge.platform.paper.lifecycle.EngineStateHandover
import com.projectcitybuild.pcbridge.platform.paper.teleportation.TeleportRecorder
import com.projectcitybuild.pcbridge.runtime.features.paperFeature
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
                )
            } else {
                commands(
                    *get<TeleportLegacyCommands>()
                        .commands(includeTeleportationCommands = false)
                        .toTypedArray(),
                )
            }
            listeners(
                get<DeathLocationListener>(),
            )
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
        factory {
            TeleportHistoryCommand(
                plugin = get<JavaPlugin>(),
                history = get(),
                remoteConfig = get(),
                go = get(),
            )
        }
        factory {
            TeleportHistoryGoCommand(
                plugin = get<JavaPlugin>(),
                history = get(),
            )
        }
        factory {
            TeleportHistoryService(
                server = get(),
                teleportHttpService = get<PCBHttp>().teleports,
                playerTeleporter = get(),
            )
        }
        factoryOf(::TeleportHistoryStorage) bind TeleportRecorder::class
        single {
            TeleportHistoryOutbox(outbox = get())
        } bind TeleportRecorder::class
        single {
            TeleportHistoryOutboxHandler(
                send = get<PCBHttp>().teleports::record,
            )
        } bind OutboxEventHandler::class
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
