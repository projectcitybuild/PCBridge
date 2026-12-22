package com.projectcitybuild.pcbridge.features.audit

import com.google.gson.reflect.TypeToken
import com.projectcitybuild.pcbridge.core.filestorage.JsonFileStorage
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxEventHandler
import com.projectcitybuild.pcbridge.core.outbox.services.ReliableEventOutbox
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.PCBHttp
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftCommandExecutionAuditStoreRequestEventsInner
import com.projectcitybuild.pcbridge.features.audit.commands.hooks.CommandBlockAuditSuppression
import com.projectcitybuild.pcbridge.features.audit.commands.hooks.CommandExecutionAuditListener
import com.projectcitybuild.pcbridge.features.audit.domain.services.CommandExecutionAuditService
import com.projectcitybuild.pcbridge.features.audit.domain.services.CommandExecutionOutboxHandler
import com.projectcitybuild.pcbridge.features.audit.domain.services.ItemTextAuditOutboxHandler
import com.projectcitybuild.pcbridge.features.audit.domain.services.ItemTextAuditService
import com.projectcitybuild.pcbridge.features.audit.listeners.ItemTextAuditListener
import com.projectcitybuild.pcbridge.runtime.features.paperFeature
import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownAction
import org.bukkit.plugin.java.JavaPlugin
import org.koin.core.module.dsl.factoryOf
import org.koin.dsl.bind
import org.koin.dsl.module

val auditModule =
    module {
        paperFeature("audit") {
            listeners(
                get<CommandExecutionAuditListener>(),
                get<ItemTextAuditListener>(),
            )
        }

        single {
            CommandExecutionOutboxHandler(
                sendBatch = get<PCBHttp>().commandExecutionAudit::record,
            )
        } bind OutboxEventHandler::class

        single {
            ItemTextAuditOutboxHandler(
                send = get<PCBHttp>().itemTextAudit::record,
            )
        } bind OutboxEventHandler::class

        single {
            ItemTextAuditService(outbox = get())
        }

        single { CommandBlockAuditSuppression() }

        single {
            val plugin = get<JavaPlugin>()
            val storage = JsonFileStorage(
                typeToken = object : TypeToken<List<MinecraftCommandExecutionAuditStoreRequestEventsInner>>() {},
            )
            CommandExecutionAuditService(
                outboxFile = plugin.dataFolder.resolve("command-execution-outbox.json"),
                storage = storage,
                outbox = get<ReliableEventOutbox>(),
            )
        } bind ShutdownAction::class

        factoryOf(::CommandExecutionAuditListener)
        factoryOf(::ItemTextAuditListener)
    }
