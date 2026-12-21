package com.projectcitybuild.pcbridge.app.paperplugin.coroutines

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import org.bukkit.plugin.Plugin
import kotlin.coroutines.CoroutineContext

/**
 * Runs coroutines on the server thread with the Bukkit scheduler.
 *
 * The loader uses this dispatcher, and not the MCCoroutine dispatcher, because a
 * engine swap ends the MCCoroutine session.
 */
class MainThreadDispatcher(
    private val plugin: Plugin,
) : CoroutineDispatcher() {
    override fun isDispatchNeeded(context: CoroutineContext): Boolean = !plugin.server.isPrimaryThread

    override fun dispatch(
        context: CoroutineContext,
        block: Runnable,
    ) {
        if (!plugin.isEnabled) {
            // The scheduler refuses tasks from a disabled plugin. Let cancelled
            // coroutines complete on a different thread.
            Dispatchers.Default.dispatch(context, block)
            return
        }
        plugin.server.scheduler.runTask(plugin, block)
    }
}
