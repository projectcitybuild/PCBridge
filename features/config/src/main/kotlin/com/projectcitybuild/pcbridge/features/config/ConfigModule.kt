package com.projectcitybuild.pcbridge.features.config

import com.projectcitybuild.pcbridge.features.config.hooks.commands.ConfigCommand
import com.projectcitybuild.pcbridge.features.config.hooks.events.ConfigChangedHandler
import com.projectcitybuild.pcbridge.runtime.features.paperFeature
import com.projectcitybuild.pcbridge.runtime.serverevents.ServerEventHandler
import org.koin.core.module.dsl.factoryOf
import org.koin.dsl.bind
import org.koin.dsl.module

val configModule =
    module {
        paperFeature("config") {
            commands(get<ConfigCommand>())
        }

        factoryOf(::ConfigCommand)

        factoryOf(::ConfigChangedHandler) bind ServerEventHandler::class
    }
