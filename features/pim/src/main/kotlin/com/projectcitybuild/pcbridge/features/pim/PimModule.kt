package com.projectcitybuild.pcbridge.features.pim

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.PCBHttp
import com.projectcitybuild.pcbridge.features.pim.domain.repositories.OpAuditRepository
import com.projectcitybuild.pcbridge.features.pim.domain.repositories.OpElevationRepository
import com.projectcitybuild.pcbridge.features.pim.domain.services.OpElevationScheduler
import com.projectcitybuild.pcbridge.features.pim.domain.services.OpElevationService
import com.projectcitybuild.pcbridge.features.pim.hooks.commands.PimCommand
import com.projectcitybuild.pcbridge.features.pim.hooks.commands.op.OpGrantCommand
import com.projectcitybuild.pcbridge.features.pim.hooks.commands.op.OpRevokeCommand
import com.projectcitybuild.pcbridge.features.pim.hooks.commands.op.OpStatusCommand
import com.projectcitybuild.pcbridge.features.pim.hooks.commands.roles.RolesDebugCommand
import com.projectcitybuild.pcbridge.features.pim.hooks.listener.OpAuditingListener
import com.projectcitybuild.pcbridge.features.pim.hooks.listener.OpClearListener
import com.projectcitybuild.pcbridge.features.pim.hooks.listener.OpDialogListener
import com.projectcitybuild.pcbridge.features.pim.hooks.listener.OpElevationResumeAction
import com.projectcitybuild.pcbridge.features.pim.hooks.listener.OpRestoreListener
import com.projectcitybuild.pcbridge.features.pim.hooks.listener.VanillaOpInterceptListener
import com.projectcitybuild.pcbridge.runtime.features.paperFeature
import com.projectcitybuild.pcbridge.runtime.lifecycle.LateAuthorizationAction
import com.projectcitybuild.pcbridge.runtime.lifecycle.OnlinePlayerResumeAction
import org.koin.core.module.dsl.factoryOf
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.binds
import org.koin.dsl.module

val pimModule =
    module {
        paperFeature("pim") {
            commands(get<PimCommand>())
            listeners(
                get<OpAuditingListener>(),
                get<OpClearListener>(),
                get<OpDialogListener>(),
                get<OpRestoreListener>(),
                get<VanillaOpInterceptListener>(),
            )
        }

        factoryOf(::OpRestoreListener)
        factoryOf(::OpElevationResumeAction) binds arrayOf(OnlinePlayerResumeAction::class, LateAuthorizationAction::class)
        factoryOf(::OpClearListener)
        factoryOf(::OpDialogListener)
        factoryOf(::VanillaOpInterceptListener)
        factoryOf(::OpAuditingListener)
        factoryOf(::PimCommand)
        factoryOf(::OpGrantCommand)
        factoryOf(::OpStatusCommand)
        factoryOf(::OpRevokeCommand)
        factoryOf(::RolesDebugCommand)
        factoryOf(::OpElevationService)

        factory {
            OpElevationRepository(
                opElevateHttpService = get<PCBHttp>().opElevate,
                session = get(),
            )
        }

        factory {
            OpAuditRepository(
                server = get(),
                opElevateHttpService = get<PCBHttp>().opElevate,
            )
        }

        singleOf(::OpElevationScheduler)
    }
