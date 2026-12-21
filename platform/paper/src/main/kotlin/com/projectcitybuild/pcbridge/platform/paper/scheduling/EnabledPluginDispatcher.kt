package com.projectcitybuild.pcbridge.platform.paper.scheduling

import com.github.shynixn.mccoroutine.bukkit.asyncDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import org.bukkit.plugin.IllegalPluginAccessException
import org.bukkit.plugin.Plugin
import kotlin.coroutines.ContinuationInterceptor
import kotlin.coroutines.CoroutineContext

/**
 * Sends coroutines to [delegate] while [plugin] is enabled, and to [fallback]
 * when [plugin] is disabled.
 *
 * The Bukkit scheduler refuses tasks from a disabled plugin. Paper disables a
 * plugin before it calls onDisable. Thus, during onDisable, a coroutine that
 * must continue on the Bukkit scheduler causes an
 * [IllegalPluginAccessException]. For example, a job that waits in a delay must
 * continue one more time to complete after you cancel it.
 */
internal class EnabledPluginDispatcher(
    private val plugin: Plugin,
    private val delegate: CoroutineDispatcher,
    private val fallback: CoroutineDispatcher = Dispatchers.Default,
) : CoroutineDispatcher() {
    override fun isDispatchNeeded(context: CoroutineContext): Boolean = true

    override fun dispatch(
        context: CoroutineContext,
        block: Runnable,
    ) {
        if (plugin.isEnabled) {
            try {
                delegate.dispatch(context, block)
                return
            } catch (_: IllegalPluginAccessException) {
                // The plugin became disabled after the check.
            }
        }
        fallback.dispatch(context, block)
    }

    override fun toString() = "EnabledPluginDispatcher(${plugin.name}, $delegate)"

    companion object {
        /**
         * Makes a dispatcher that uses the async thread pool of the Bukkit
         * scheduler while [plugin] is enabled.
         */
        fun async(plugin: Plugin) = EnabledPluginDispatcher(
            plugin = plugin,
            delegate = plugin.asyncDispatcher[ContinuationInterceptor] as CoroutineDispatcher,
        )
    }
}
