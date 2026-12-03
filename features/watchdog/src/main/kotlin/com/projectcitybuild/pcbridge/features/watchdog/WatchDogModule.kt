package com.projectcitybuild.pcbridge.features.watchdog

import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxEventHandler
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.PCBHttp
import com.projectcitybuild.pcbridge.features.watchdog.domain.services.InventoryAlertProducer
import com.projectcitybuild.pcbridge.features.watchdog.domain.services.InventoryIntegrityScanner
import com.projectcitybuild.pcbridge.features.watchdog.domain.services.WatchdogAlertOutboxHandler
import com.projectcitybuild.pcbridge.features.watchdog.listeners.InventoryScanJoinListener
import com.projectcitybuild.pcbridge.runtime.features.paperFeature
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
            InventoryIntegrityScanner(
                logger = get<JavaPlugin>().logger,
            )
        }

        single {
            InventoryAlertProducer(
                outbox = get(),
                logger = get<JavaPlugin>().logger,
            )
        }

        single {
            WatchdogAlertOutboxHandler(
                alertHttpService = get<PCBHttp>().alerts,
                logger = get<JavaPlugin>().logger,
            )
        } bind OutboxEventHandler::class

        factoryOf(::InventoryScanJoinListener)
    }
