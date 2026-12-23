package com.projectcitybuild.pcbridge.features.nickname

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.PCBHttp
import com.projectcitybuild.pcbridge.features.nickname.domain.repositories.NicknameRepository
import com.projectcitybuild.pcbridge.features.nickname.domain.services.NicknameDisplay
import com.projectcitybuild.pcbridge.features.nickname.hooks.commands.NickCommand
import com.projectcitybuild.pcbridge.features.nickname.hooks.listeners.NicknameListener
import com.projectcitybuild.pcbridge.runtime.features.paperFeature
import com.projectcitybuild.pcbridge.runtime.lifecycle.LateAuthorizationAction
import org.bukkit.plugin.java.JavaPlugin
import org.koin.core.module.dsl.factoryOf
import org.koin.dsl.bind
import org.koin.dsl.module

val nicknameModule =
    module {
        paperFeature("nickname") {
            commands(get<NickCommand>())
            listeners(get<NicknameListener>())
        }

        factory {
            NicknameRepository(
                playerHttpService = get<PCBHttp>().players,
                nicknameChangeHttpService = get<PCBHttp>().nicknameChanges,
                session = get(),
            )
        }
        factoryOf(::NicknameDisplay)
        factory { NicknameListener(get(), get(), get()) } bind LateAuthorizationAction::class
        factory { NickCommand(plugin = get<JavaPlugin>(), server = get(), nicknames = get(), display = get()) }
    }
