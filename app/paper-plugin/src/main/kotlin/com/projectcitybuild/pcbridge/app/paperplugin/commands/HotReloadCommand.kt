package com.projectcitybuild.pcbridge.app.paperplugin.commands

import com.mojang.brigadier.Command
import com.mojang.brigadier.tree.LiteralCommandNode
import com.projectcitybuild.pcbridge.app.paperplugin.LoaderMessages
import com.projectcitybuild.pcbridge.app.paperplugin.engine.EngineRuntime
import com.projectcitybuild.pcbridge.app.paperplugin.engine.HotReloadResult
import com.projectcitybuild.pcbridge.app.paperplugin.reason
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.Commands
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.bukkit.command.CommandSender
import org.bukkit.plugin.java.JavaPlugin
import java.util.logging.Level

/**
 * `/pcbridge hotreload`: replaces the engine with the newest engine JAR.
 *
 * The loader owns this command, thus it is not in the command DSL of the
 * engine. It works when no engine is active.
 */
class HotReloadCommand(
    private val plugin: JavaPlugin,
    private val scope: CoroutineScope,
    private val runtime: EngineRuntime,
) {
    fun node(): LiteralCommandNode<CommandSourceStack> = Commands
        .literal(NAME)
        .requires { it.sender.hasPermission(PERMISSION) }
        .executes { context ->
            val sender = context.source.sender
            // Run the swap after the command returns, not inside the command
            // dispatcher.
            plugin.server.scheduler.runTask(plugin, Runnable { scope.launch { run(sender) } })
            Command.SINGLE_SUCCESS
        }.build()

    private suspend fun run(sender: CommandSender) {
        sender.sendMessage(LoaderMessages.hotReloadStarted())

        val result = try {
            runtime.hotReload()
        } catch (failure: Throwable) {
            if (failure is CancellationException) throw failure
            plugin.logger.log(Level.SEVERE, "Hot reload failed", failure)
            sender.sendMessage(LoaderMessages.hotReloadUnexpectedFailure(failure.reason()))
            return
        }

        when (result) {
            is HotReloadResult.Swapped -> {
                sender.sendMessage(LoaderMessages.hotReloadSwapped(result.label, result.interruption))
                result.stopFailure?.let {
                    sender.sendMessage(LoaderMessages.hotReloadOldEngineStopFailed(it.reason()))
                }
                if (result.enginesInMemory > 0) {
                    sender.sendMessage(LoaderMessages.hotReloadEnginesInMemory(result.enginesInMemory))
                }
            }
            is HotReloadResult.CommandsChanged -> {
                plugin.logger.warning(
                    "Command tree differences:\n" +
                        (result.diff.removed.map { "- $it" } + result.diff.added.map { "+ $it" }).joinToString("\n"),
                )
                sender.sendMessage(LoaderMessages.hotReloadCommandsChanged(result.label, result.diff))
            }
            is HotReloadResult.LoadFailed ->
                sender.sendMessage(LoaderMessages.hotReloadLoadFailed(result.failure.reason()))
            is HotReloadResult.RolledBack ->
                sender.sendMessage(LoaderMessages.hotReloadRolledBack(result.label, result.failure.reason()))
            is HotReloadResult.NoEngineActive ->
                sender.sendMessage(LoaderMessages.hotReloadNoEngineActive(result.failure.reason()))
            HotReloadResult.InProgress ->
                sender.sendMessage(LoaderMessages.hotReloadInProgress())
        }
    }

    companion object {
        const val NAME = "hotreload"

        /**
         * The permission is a string, not a PermissionNode, because the loader
         * must not contain engine modules.
         */
        const val PERMISSION = "pcbridge.engine.hotreload"
    }
}
