package com.projectcitybuild.pcbridge.features.watchdog

import com.projectcitybuild.pcbridge.core.localconfig.LocalConfig
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxEventHandler
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.PCBHttp
import com.projectcitybuild.pcbridge.features.watchdog.domain.rules.watchdogItemIntegrityRules
import com.projectcitybuild.pcbridge.features.watchdog.domain.services.InventoryAlertChatReporter
import com.projectcitybuild.pcbridge.features.watchdog.domain.services.InventoryAlertProducer
import com.projectcitybuild.pcbridge.features.watchdog.domain.services.InventoryAlertReporter
import com.projectcitybuild.pcbridge.features.watchdog.domain.services.InventoryIntegrityScanner
import com.projectcitybuild.pcbridge.features.watchdog.domain.services.WatchdogAlertOutboxHandler
import com.projectcitybuild.pcbridge.features.watchdog.listeners.InventoryScanJoinListener
import com.projectcitybuild.pcbridge.runtime.features.paperFeature
import com.projectcitybuild.pcbridge.runtime.remoteconfig.RemoteConfig
import org.bukkit.plugin.java.JavaPlugin
import org.koin.core.module.dsl.factoryOf
import org.koin.dsl.bind
import org.koin.dsl.module

val watchDogModule =
    module {
        paperFeature("watchdog") {
            listeners(get<InventoryScanJoinListener>())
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

        single<InventoryAlertReporter> {
            val localConfig = get<LocalConfig>().get()
            val plugin = get<JavaPlugin>()

            if (localConfig.environment.isE2e) {
                InventoryAlertChatReporter(
                    server = plugin.server,
                    environment = localConfig.environment,
                )
            } else {
                InventoryAlertProducer(
                    outbox = get(),
                    logger = plugin.logger,
                )
            }
        }

        single {
            WatchdogAlertOutboxHandler(
                alertHttpService = get<PCBHttp>().alerts,
                logger = get<JavaPlugin>().logger,
            )
        } bind OutboxEventHandler::class

        factoryOf(::InventoryScanJoinListener)
    }
