package com.projectcitybuild.pcbridge.features.stats

import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxEventHandler
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.PCBHttp
import com.projectcitybuild.pcbridge.features.stats.domain.StatsCollector
import com.projectcitybuild.pcbridge.features.stats.domain.StatsOutboxHandler
import com.projectcitybuild.pcbridge.features.stats.hooks.listeners.AfkChangeListener
import com.projectcitybuild.pcbridge.features.stats.hooks.listeners.BlockChangeListener
import com.projectcitybuild.pcbridge.features.stats.hooks.listeners.CombatStatsListener
import com.projectcitybuild.pcbridge.features.stats.hooks.listeners.PlayerActivityListener
import com.projectcitybuild.pcbridge.features.stats.hooks.listeners.PlayerMovementListener
import com.projectcitybuild.pcbridge.features.stats.hooks.listeners.WorldTimeResumeAction
import com.projectcitybuild.pcbridge.runtime.features.paperFeature
import com.projectcitybuild.pcbridge.runtime.lifecycle.BackgroundService
import com.projectcitybuild.pcbridge.runtime.lifecycle.OnlinePlayerResumeAction
import org.bukkit.plugin.java.JavaPlugin
import org.koin.core.module.dsl.factoryOf
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.bind
import org.koin.dsl.module

val statsModule =
    module {
        paperFeature("stats") {
            listeners(
                get<AfkChangeListener>(),
                get<BlockChangeListener>(),
                get<PlayerMovementListener>(),
                get<CombatStatsListener>(),
                get<PlayerActivityListener>(),
            )
        }

        factoryOf(::BlockChangeListener)
        factoryOf(::AfkChangeListener)
        factoryOf(::PlayerMovementListener)
        factoryOf(::CombatStatsListener)
        factoryOf(::PlayerActivityListener)
        factoryOf(::WorldTimeResumeAction) bind OnlinePlayerResumeAction::class

        single {
            StatsOutboxHandler(
                statsHttpService = get<PCBHttp>().stats,
                logger = get<JavaPlugin>().logger,
            )
        } bind OutboxEventHandler::class

        single {
            StatsCollector(
                outbox = get(),
                remoteConfig = get(),
                errorTracker = get(),
            )
        }

        singleOf(::StatsBackgroundService) bind BackgroundService::class
    }
