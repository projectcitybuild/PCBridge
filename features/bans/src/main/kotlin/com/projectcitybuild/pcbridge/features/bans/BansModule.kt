package com.projectcitybuild.pcbridge.features.bans

import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxEventHandler
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.PCBHttp
import com.projectcitybuild.pcbridge.features.bans.domain.actions.CheckBan
import com.projectcitybuild.pcbridge.features.bans.domain.actions.CreateUuidBan
import com.projectcitybuild.pcbridge.features.bans.domain.actions.UnbanUuid
import com.projectcitybuild.pcbridge.features.bans.domain.services.BanOutboxHandler
import com.projectcitybuild.pcbridge.features.bans.hooks.commands.BanCommand
import com.projectcitybuild.pcbridge.features.bans.hooks.commands.UnbanCommand
import com.projectcitybuild.pcbridge.features.bans.hooks.listeners.BanDialogListener
import com.projectcitybuild.pcbridge.features.bans.hooks.listeners.BanRefreshAction
import com.projectcitybuild.pcbridge.features.bans.hooks.listeners.BanWebhookListener
import com.projectcitybuild.pcbridge.features.bans.hooks.middleware.BanConnectionMiddleware
import com.projectcitybuild.pcbridge.features.bans.hooks.middleware.LocalBanPreAuthorizationCheck
import com.projectcitybuild.pcbridge.features.bans.hooks.webhooks.IpBanWebhookRoute
import com.projectcitybuild.pcbridge.features.bans.hooks.webhooks.UuidBanWebhookRoute
import com.projectcitybuild.pcbridge.platform.paper.commands.CommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.webserver.WebhookRoute
import com.projectcitybuild.pcbridge.runtime.connection.ConnectionPreAuthorizationCheck
import com.projectcitybuild.pcbridge.runtime.features.paperFeature
import com.projectcitybuild.pcbridge.runtime.lifecycle.PlayerDataRefreshAction
import org.bukkit.plugin.java.JavaPlugin
import org.koin.core.module.dsl.factoryOf
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.bind
import org.koin.dsl.module

val bansModule =
    module {
        paperFeature("bans") {
            commands(
                get<BanCommand>(),
                get<UnbanCommand>(),
            )
            listeners(
                get<BanWebhookListener>(),
                get<BanDialogListener>(),
            )
            connectionMiddleware(get<BanConnectionMiddleware>(), priority = 100)
        }

        factoryOf(::CheckBan)
        single {
            BanOutboxHandler(
                uuidBanHttpService = get<PCBHttp>().uuidBans,
                localBanStore = get(),
                logger = get<JavaPlugin>().logger,
            )
        } bind OutboxEventHandler::class
        single {
            LocalBanPreAuthorizationCheck(localBanStore = get())
        } bind ConnectionPreAuthorizationCheck::class
        factoryOf(::BanConnectionMiddleware)
        factoryOf(::BanWebhookListener)
        factoryOf(::BanRefreshAction) bind PlayerDataRefreshAction::class
        factoryOf(::BanDialogListener)
        factory {
            BanCommand(
                plugin = get(),
                server = get(),
                taskExecutor = get<CommandTaskExecutor>(),
            )
        }

        factoryOf(::CreateUuidBan)
        factoryOf(::UnbanUuid)
        factory {
            UnbanCommand(
                plugin = get(),
                unbanUuid = get(),
                taskExecutor = get<CommandTaskExecutor>(),
            )
        }

        singleOf(::UuidBanWebhookRoute) bind WebhookRoute::class
        singleOf(::IpBanWebhookRoute) bind WebhookRoute::class
    }
