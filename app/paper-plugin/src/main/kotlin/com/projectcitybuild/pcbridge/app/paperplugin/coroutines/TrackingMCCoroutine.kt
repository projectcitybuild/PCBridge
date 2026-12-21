package com.projectcitybuild.pcbridge.app.paperplugin.coroutines

import com.github.shynixn.mccoroutine.bukkit.CoroutineSession
import com.github.shynixn.mccoroutine.bukkit.MCCoroutine
import com.github.shynixn.mccoroutine.bukkit.impl.MCCoroutineImpl
import org.bukkit.plugin.Plugin

/**
 * An MCCoroutine driver that lets the loader end the coroutine session of the
 * plugin.
 *
 * MCCoroutine keeps one session for each plugin, and ends it only when the plugin
 * is disabled. An engine swap does not disable the plugin. Thus the loader ends
 * the session itself, which cancels all coroutines that the old engine started.
 * The next call to MCCoroutine starts a new session.
 */
class TrackingMCCoroutine : MCCoroutine {
    private val delegate = MCCoroutineImpl()

    init {
        current = this
    }

    override fun getCoroutineSession(plugin: Plugin): CoroutineSession = delegate.getCoroutineSession(plugin)

    override fun disable(plugin: Plugin) = delegate.disable(plugin)

    companion object {
        @Volatile
        private var current: TrackingMCCoroutine? = null

        /**
         * Sets this class as the MCCoroutine driver. Call this before the first
         * use of MCCoroutine.
         */
        fun install() {
            MCCoroutine.Driver = TrackingMCCoroutine::class.java.name
        }

        /**
         * Ends the coroutine session of [plugin].
         *
         * @return false if MCCoroutine did not use this driver.
         */
        fun endSession(plugin: Plugin): Boolean {
            val driver = current ?: return false
            driver.disable(plugin)
            return true
        }
    }
}
