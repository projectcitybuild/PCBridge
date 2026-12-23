package com.projectcitybuild.pcbridge.platform.paper.commands

import com.github.shynixn.mccoroutine.bukkit.CoroutineTimings
import com.github.shynixn.mccoroutine.bukkit.launch
import com.github.shynixn.mccoroutine.bukkit.minecraftDispatcher
import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.platform.paper.coroutines.WorkInProgress
import io.papermc.paper.command.brigadier.CommandSourceStack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.bukkit.plugin.Plugin

fun interface CommandTaskExecutor {
    fun execute(task: suspend () -> Unit)
}

class PluginCommandTaskExecutor(
    private val plugin: Plugin,
) : CommandTaskExecutor {
    override fun execute(task: suspend () -> Unit) {
        plugin.launch(plugin.minecraftDispatcher + object : CoroutineTimings() {}) {
            task()
        }
    }
}

class CoroutineScopeCommandTaskExecutor(
    private val scope: CoroutineScope,
) : CommandTaskExecutor {
    override fun execute(task: suspend () -> Unit) {
        scope.launch {
            task()
        }
    }
}

/**
 * Executes a command, and tells its sender if a hot reload interrupts it.
 */
internal fun CommandTaskExecutor.executeCommand(
    source: Any?,
    command: suspend () -> Unit,
) = execute {
    WorkInProgress.track(
        onInterrupted = { (source as? CommandSourceStack)?.sender?.sendMessage(l10n.errors.commandInterrupted) },
        block = command,
    )
}
