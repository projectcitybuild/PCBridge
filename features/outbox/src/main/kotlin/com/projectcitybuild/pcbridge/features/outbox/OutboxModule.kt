package com.projectcitybuild.pcbridge.features.outbox

import com.projectcitybuild.pcbridge.features.outbox.hooks.commands.OutboxCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.CommandTaskExecutor
import com.projectcitybuild.pcbridge.runtime.features.paperFeature
import org.koin.dsl.module

val outboxModule = module {
    paperFeature("outbox") {
        utilityCommands(
            get<OutboxCommand>(),
        )
    }

    factory {
        OutboxCommand(
            plugin = get(),
            outbox = get(),
            taskExecutor = get<CommandTaskExecutor>(),
        )
    }
}
