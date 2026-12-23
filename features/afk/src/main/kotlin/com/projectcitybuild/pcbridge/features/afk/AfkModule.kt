package com.projectcitybuild.pcbridge.features.afk

import com.github.shynixn.mccoroutine.bukkit.minecraftDispatcher
import com.projectcitybuild.pcbridge.core.localconfig.LocalConfig
import com.projectcitybuild.pcbridge.features.afk.domain.services.AfkIdleChecker
import com.projectcitybuild.pcbridge.features.afk.domain.services.AfkService
import com.projectcitybuild.pcbridge.features.afk.hooks.commands.AfkCommand
import com.projectcitybuild.pcbridge.features.afk.hooks.listeners.AfkActivityListener
import com.projectcitybuild.pcbridge.runtime.features.paperFeature
import com.projectcitybuild.pcbridge.runtime.lifecycle.BackgroundService
import org.bukkit.plugin.java.JavaPlugin
import org.koin.core.module.dsl.factoryOf
import org.koin.dsl.bind
import org.koin.dsl.module

val afkModule =
    module {
        paperFeature("afk") {
            if (get<LocalConfig>().get().afkEnabled) {
                commands(get<AfkCommand>())
                listeners(get<AfkActivityListener>())
            }
        }

        single {
            AfkService(
                server = get(),
                session = get(),
                eventBroadcaster = get(),
                localizedTime = get(),
                minecraftDispatcher = { get<JavaPlugin>().minecraftDispatcher },
            )
        }
        single {
            AfkIdleChecker(
                afkService = get(),
                localConfig = get(),
            )
        } bind BackgroundService::class
        factory { AfkCommand(plugin = get<JavaPlugin>(), afkService = get()) }
        factoryOf(::AfkActivityListener)
    }
