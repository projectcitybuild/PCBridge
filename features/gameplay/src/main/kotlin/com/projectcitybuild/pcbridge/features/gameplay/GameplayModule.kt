package com.projectcitybuild.pcbridge.features.gameplay

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.PCBHttp
import com.projectcitybuild.pcbridge.features.gameplay.domain.data.SpeedType
import com.projectcitybuild.pcbridge.features.gameplay.domain.services.PlayerSpeedService
import com.projectcitybuild.pcbridge.features.gameplay.domain.services.PlayerTimeService
import com.projectcitybuild.pcbridge.features.gameplay.domain.services.PlayerWeatherService
import com.projectcitybuild.pcbridge.features.gameplay.domain.services.WorldTimeService
import com.projectcitybuild.pcbridge.features.gameplay.domain.services.WorldWeatherService
import com.projectcitybuild.pcbridge.features.gameplay.hooks.commands.BurnCommand
import com.projectcitybuild.pcbridge.features.gameplay.hooks.commands.DieCommand
import com.projectcitybuild.pcbridge.features.gameplay.hooks.commands.ExtinguishCommand
import com.projectcitybuild.pcbridge.features.gameplay.hooks.commands.FeedCommand
import com.projectcitybuild.pcbridge.features.gameplay.hooks.commands.GameModeCommand
import com.projectcitybuild.pcbridge.features.gameplay.hooks.commands.GodCommand
import com.projectcitybuild.pcbridge.features.gameplay.hooks.commands.HealCommand
import com.projectcitybuild.pcbridge.features.gameplay.hooks.commands.IceCommand
import com.projectcitybuild.pcbridge.features.gameplay.hooks.commands.KillCommand
import com.projectcitybuild.pcbridge.features.gameplay.hooks.commands.PlayerTimeCommand
import com.projectcitybuild.pcbridge.features.gameplay.hooks.commands.PlayerWeatherCommand
import com.projectcitybuild.pcbridge.features.gameplay.hooks.commands.PurgeCommand
import com.projectcitybuild.pcbridge.features.gameplay.hooks.commands.SpeedCommand
import com.projectcitybuild.pcbridge.features.gameplay.hooks.commands.TimeCommand
import com.projectcitybuild.pcbridge.features.gameplay.hooks.commands.WeatherCommand
import com.projectcitybuild.pcbridge.features.gameplay.hooks.commands.XpCommand
import com.projectcitybuild.pcbridge.features.gameplay.hooks.listeners.PlayerSpeedJoinListener
import com.projectcitybuild.pcbridge.runtime.features.paperFeature
import com.projectcitybuild.pcbridge.runtime.lifecycle.MissedJoinAction
import org.koin.core.module.dsl.factoryOf
import org.koin.dsl.bind
import org.koin.dsl.module

val gameplayModule =
    module {
        paperFeature("gameplay") {
            commands(
                get<BurnCommand>(),
                get<ExtinguishCommand>(),
                get<FeedCommand>(),
                get<GameModeCommand>(),
                get<GodCommand>(),
                get<HealCommand>(),
                get<IceCommand>(),
                get<KillCommand>(),
                get<PurgeCommand>(),
                get<DieCommand>(),
                get<XpCommand>(),
                get<TimeCommand>(),
                get<PlayerTimeCommand>(),
                get<WeatherCommand>(),
                get<PlayerWeatherCommand>(),
                SpeedCommand(SpeedType.FLY, get(), get(), get()),
                SpeedCommand(SpeedType.WALK, get(), get(), get()),
            )
            listeners(get<PlayerSpeedJoinListener>())
        }

        factory { PlayerSpeedService(playerHttpService = get<PCBHttp>().players) }
        factory { PlayerSpeedJoinListener(speedService = get()) } bind MissedJoinAction::class
        factoryOf(::BurnCommand)
        factoryOf(::ExtinguishCommand)
        factoryOf(::FeedCommand)
        factoryOf(::GameModeCommand)
        factoryOf(::GodCommand)
        factoryOf(::HealCommand)
        factoryOf(::IceCommand)
        factoryOf(::KillCommand)
        factoryOf(::PurgeCommand)
        factoryOf(::DieCommand)
        factoryOf(::XpCommand)
        factoryOf(::PlayerTimeService)
        factoryOf(::PlayerWeatherService)
        factoryOf(::WorldTimeService)
        factoryOf(::WorldWeatherService)
        factoryOf(::TimeCommand)
        factoryOf(::PlayerTimeCommand)
        factoryOf(::WeatherCommand)
        factoryOf(::PlayerWeatherCommand)
    }
