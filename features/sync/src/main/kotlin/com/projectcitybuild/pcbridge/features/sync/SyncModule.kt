package com.projectcitybuild.pcbridge.features.sync

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.PCBHttp
import com.projectcitybuild.pcbridge.features.sync.domain.actions.SyncPlayer
import com.projectcitybuild.pcbridge.features.sync.hooks.commands.SyncCommand
import com.projectcitybuild.pcbridge.features.sync.hooks.events.PlayerChangedHandler
import com.projectcitybuild.pcbridge.runtime.connection.ConnectionRepository
import com.projectcitybuild.pcbridge.runtime.features.paperFeature
import com.projectcitybuild.pcbridge.runtime.lifecycle.PlayerDataRefreshAction
import com.projectcitybuild.pcbridge.runtime.serverevents.ServerEventHandler
import org.koin.core.module.dsl.factoryOf
import org.koin.dsl.bind
import org.koin.dsl.module

val syncModule =
    module {
        paperFeature("sync") {
            commands(get<SyncCommand>())
        }

        factory {
            SyncPlayer(
                session = get(),
                time = get(),
                connectionRepository = get(),
                server = get(),
                eventBroadcaster = get(),
                refreshActions = { getAll<PlayerDataRefreshAction>() },
            )
        }
        factoryOf(::SyncCommand)

        factory {
            ConnectionRepository(
                httpService = get<PCBHttp>().connection,
            )
        }

        factoryOf(::PlayerChangedHandler) bind ServerEventHandler::class
    }
