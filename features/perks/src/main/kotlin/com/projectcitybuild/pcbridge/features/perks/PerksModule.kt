package com.projectcitybuild.pcbridge.features.perks

import com.projectcitybuild.pcbridge.features.perks.hooks.listeners.PurchasedPermissionsListener
import com.projectcitybuild.pcbridge.runtime.features.paperFeature
import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownAction
import org.koin.core.module.dsl.factoryOf
import org.koin.dsl.bind
import org.koin.dsl.module

/**
 * Gives players the permissions that they bought in PCB.
 */
val perksModule =
    module {
        paperFeature("perks") {
            listeners(get<PurchasedPermissionsListener>())
        }

        factoryOf(::PurchasedPermissionsListener)
        factoryOf(::PurchasedPermissionsShutdown) bind ShutdownAction::class
    }
