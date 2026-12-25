package com.projectcitybuild.pcbridge.features.sync

import com.projectcitybuild.pcbridge.features.sync.hooks.commands.SyncCommand
import com.projectcitybuild.pcbridge.features.sync.hooks.events.PlayerChangedHandler
import com.projectcitybuild.pcbridge.runtime.features.paperFeature
import com.projectcitybuild.pcbridge.runtime.serverevents.ServerEventHandler
import org.koin.core.module.dsl.factoryOf
import org.koin.dsl.bind
import org.koin.dsl.module

val syncModule =
    module {
        paperFeature("sync") {
            commands(get<SyncCommand>())
        }

        factoryOf(::SyncCommand)

        factoryOf(::PlayerChangedHandler) bind ServerEventHandler::class
    }
