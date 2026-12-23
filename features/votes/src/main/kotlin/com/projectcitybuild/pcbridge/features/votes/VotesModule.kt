package com.projectcitybuild.pcbridge.features.votes

import com.github.shynixn.mccoroutine.bukkit.minecraftDispatcher
import com.projectcitybuild.pcbridge.core.localconfig.LocalConfig
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxEventHandler
import com.projectcitybuild.pcbridge.core.outbox.services.ReliableEventOutbox
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.PCBHttp
import com.projectcitybuild.pcbridge.features.votes.domain.services.PendingVoteStore
import com.projectcitybuild.pcbridge.features.votes.domain.services.VoteOutboxHandler
import com.projectcitybuild.pcbridge.features.votes.domain.services.VoteProcessor
import com.projectcitybuild.pcbridge.features.votes.domain.services.VoteServer
import com.projectcitybuild.pcbridge.features.votes.domain.services.VotifierKeyStore
import com.projectcitybuild.pcbridge.runtime.lifecycle.BackgroundService
import org.bukkit.plugin.java.JavaPlugin
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.bind
import org.koin.dsl.module

val votesModule = module {
    single {
        VoteOutboxHandler(
            voteHttpService = get<PCBHttp>().votes,
            playerLookup = get(),
            server = get(),
            minecraftDispatcher = { get<JavaPlugin>().minecraftDispatcher },
            logger = get<JavaPlugin>().logger,
        )
    } bind OutboxEventHandler::class

    single {
        VoteProcessor(
            outbox = get<ReliableEventOutbox>(),
            logger = get<JavaPlugin>().logger,
            pendingVotes = PendingVoteStore(
                get<JavaPlugin>()
                    .dataFolder
                    .toPath()
                    .resolve("votifier")
                    .resolve("pending-votes.json"),
            ),
        )
    }

    single {
        VotifierKeyStore(
            directory = get<JavaPlugin>()
                .dataFolder
                .toPath()
                .resolve("votifier"),
        )
    }

    single {
        val plugin = get<JavaPlugin>()

        VoteServer(
            config = get<LocalConfig>().get().votifier,
            keyStore = get(),
            voteHandler = get<VoteProcessor>()::process,
            logger = plugin.logger,
            onStart = get<VoteProcessor>()::start,
            onStop = get<VoteProcessor>()::stop,
            socketHandover = get(),
        )
    }

    singleOf(::VoteBackgroundService) bind BackgroundService::class
}
