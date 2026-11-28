package com.projectcitybuild.pcbridge.features.votes

import com.github.shynixn.mccoroutine.bukkit.minecraftDispatcher
import com.projectcitybuild.pcbridge.core.localconfig.LocalConfig
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.PCBHttp
import com.projectcitybuild.pcbridge.runtime.playerlookup.PlayerLookup
import org.bukkit.plugin.java.JavaPlugin
import org.koin.dsl.module

val votesModule = module {
    single {
        VoteProcessor(
            playerLookup = get<PlayerLookup>(),
            voteHttpService = get<PCBHttp>().votes,
            server = get(),
            minecraftDispatcher = { get<JavaPlugin>().minecraftDispatcher },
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
        )
    }
}
