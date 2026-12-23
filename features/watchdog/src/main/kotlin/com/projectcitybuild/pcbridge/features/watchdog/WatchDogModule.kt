package com.projectcitybuild.pcbridge.features.watchdog

import com.projectcitybuild.pcbridge.core.localconfig.LocalConfig
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxEventHandler
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.PCBHttp
import com.projectcitybuild.pcbridge.features.watchdog.domain.rules.watchdogItemIntegrityRules
import com.projectcitybuild.pcbridge.features.watchdog.domain.services.AlertReporter
import com.projectcitybuild.pcbridge.features.watchdog.domain.services.ChatAlerter
import com.projectcitybuild.pcbridge.features.watchdog.domain.services.InventoryIntegrityScanner
import com.projectcitybuild.pcbridge.features.watchdog.domain.services.OnlineStaffAlertReporter
import com.projectcitybuild.pcbridge.features.watchdog.domain.services.OutboxAlerter
import com.projectcitybuild.pcbridge.features.watchdog.domain.services.WatchdogAlertOutboxHandler
import com.projectcitybuild.pcbridge.features.watchdog.listeners.FlaggedConnectionJoinListener
import com.projectcitybuild.pcbridge.features.watchdog.listeners.InventoryScanJoinListener
import com.projectcitybuild.pcbridge.runtime.features.paperFeature
import com.projectcitybuild.pcbridge.runtime.lifecycle.LateAuthorizationAction
import com.projectcitybuild.pcbridge.runtime.lifecycle.MissedJoinAction
import com.projectcitybuild.pcbridge.runtime.remoteconfig.RemoteConfig
import org.bukkit.plugin.java.JavaPlugin
import org.koin.core.module.dsl.factoryOf
import org.koin.dsl.bind
import org.koin.dsl.binds
import org.koin.dsl.module

val watchDogModule =
    module {
        paperFeature("watchdog") {
            listeners(
                get<InventoryScanJoinListener>(),
                get<FlaggedConnectionJoinListener>(),
            )
        }

        single {
            val plugin = get<JavaPlugin>()
            val remoteConfig = get<RemoteConfig>()
            InventoryIntegrityScanner(
                logger = plugin.logger,
                potionRules = {
                    emptyList()
                },
                configuredRules = {
                    watchdogItemIntegrityRules(
                        config = remoteConfig.latest.config.watchdog.itemIntegrity,
                        logger = plugin.logger,
                    )
                },
            )
        }

        single<AlertReporter> {
            val localConfig = get<LocalConfig>().get()
            val plugin = get<JavaPlugin>()

            val destination: AlertReporter = if (localConfig.environment.isE2e) {
                ChatAlerter(
                    server = plugin.server,
                    environment = localConfig.environment,
                )
            } else {
                OutboxAlerter(
                    outbox = get(),
                    logger = plugin.logger,
                )
            }

            OnlineStaffAlertReporter(
                server = plugin.server,
                destination = destination,
            )
        }

        single {
            WatchdogAlertOutboxHandler(
                alertHttpService = get<PCBHttp>().alerts,
                logger = get<JavaPlugin>().logger,
            )
        } bind OutboxEventHandler::class

        factoryOf(::InventoryScanJoinListener) bind MissedJoinAction::class
        factoryOf(::FlaggedConnectionJoinListener) binds arrayOf(MissedJoinAction::class, LateAuthorizationAction::class)
    }
