package com.projectcitybuild.pcbridge.features.discordbridge

import com.projectcitybuild.pcbridge.platform.paper.lifecycle.EngineStateHandover
import com.projectcitybuild.pcbridge.runtime.chat.ChatForwarder
import com.projectcitybuild.pcbridge.runtime.lifecycle.BackgroundService
import org.koin.core.module.dsl.factoryOf
import org.koin.dsl.bind
import org.koin.dsl.binds
import org.koin.dsl.module

/**
 * This module does not register a listener: [DiscordBridgeLifecycle] registers
 * the listener for player events only if the server has a Discord bot.
 */
val discordBridgeModule =
    module {
        single { DiscordBridgeService(localConfig = get()) } bind ChatForwarder::class
        single {
            DiscordBridgeLifecycle(
                plugin = get(),
                discordBridge = get(),
                playerEventListener = get(),
            )
        } binds arrayOf(BackgroundService::class, EngineStateHandover::class)
        factoryOf(::DiscordPlayerEventListener)
    }
