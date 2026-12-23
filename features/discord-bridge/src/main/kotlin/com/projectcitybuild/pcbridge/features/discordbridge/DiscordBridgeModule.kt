package com.projectcitybuild.pcbridge.features.discordbridge

import com.projectcitybuild.pcbridge.runtime.chat.ChatForwarder
import com.projectcitybuild.pcbridge.runtime.lifecycle.BackgroundService
import org.koin.core.module.dsl.factoryOf
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.bind
import org.koin.dsl.module

/**
 * This module does not register a listener: [DiscordBridgeLifecycle] registers
 * the listener for player events only if the bot can send those events.
 */
val discordBridgeModule =
    module {
        singleOf(::DiscordBridgeService) bind ChatForwarder::class
        singleOf(::DiscordBridgeLifecycle) bind BackgroundService::class
        factoryOf(::DiscordPlayerEventListener)
    }
