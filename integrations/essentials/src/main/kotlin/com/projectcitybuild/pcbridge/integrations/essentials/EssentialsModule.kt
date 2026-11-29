package com.projectcitybuild.pcbridge.integrations.essentials

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.PCBHttp
import com.projectcitybuild.pcbridge.runtime.integrations.PaperIntegration
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.bind
import org.koin.dsl.module

val essentialsModule =
    module {
        factory { get<PCBHttp>().nicknameChanges }
        singleOf(::EssentialsIntegration) bind PaperIntegration::class
    }
