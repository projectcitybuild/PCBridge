package com.projectcitybuild.pcbridge.features.social

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.PCBHttp
import com.projectcitybuild.pcbridge.features.social.domain.SocialService
import com.projectcitybuild.pcbridge.features.social.hooks.commands.BlockCommand
import com.projectcitybuild.pcbridge.features.social.hooks.commands.BlockListCommand
import com.projectcitybuild.pcbridge.features.social.hooks.commands.FriendCommand
import com.projectcitybuild.pcbridge.features.social.hooks.commands.UnblockCommand
import com.projectcitybuild.pcbridge.features.social.hooks.listeners.BlockedConnectionMessageListener
import com.projectcitybuild.pcbridge.features.social.hooks.listeners.FriendRequestReminderListener
import com.projectcitybuild.pcbridge.runtime.features.paperFeature
import org.bukkit.plugin.java.JavaPlugin
import org.koin.core.module.dsl.factoryOf
import org.koin.dsl.module

val socialModule =
    module {
        paperFeature("social") {
            commands(
                get<BlockCommand>(),
                get<UnblockCommand>(),
                get<BlockListCommand>(),
                get<FriendCommand>(),
            )
            listeners(
                get<BlockedConnectionMessageListener>(),
                get<FriendRequestReminderListener>(),
            )
        }

        factory {
            SocialService(
                server = get(),
                httpService = get<PCBHttp>().social,
                playerLookup = get(),
                playerBlocks = get(),
            )
        }

        factory { BlockCommand(plugin = get<JavaPlugin>(), socialService = get()) }
        factory { UnblockCommand(plugin = get<JavaPlugin>(), socialService = get()) }
        factory { BlockListCommand(plugin = get<JavaPlugin>(), socialService = get()) }
        factory { FriendCommand(plugin = get<JavaPlugin>(), socialService = get()) }

        factoryOf(::BlockedConnectionMessageListener)
        factoryOf(::FriendRequestReminderListener)
    }
