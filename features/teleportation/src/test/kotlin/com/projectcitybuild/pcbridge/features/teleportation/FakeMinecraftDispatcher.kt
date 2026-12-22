package com.projectcitybuild.pcbridge.features.teleportation

import com.github.shynixn.mccoroutine.bukkit.CoroutineSession
import com.github.shynixn.mccoroutine.bukkit.MCCoroutine
import com.github.shynixn.mccoroutine.bukkit.minecraftDispatcher
import kotlinx.coroutines.CoroutineScope
import org.bukkit.plugin.Plugin
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import kotlin.coroutines.CoroutineContext

/**
 * Makes `plugin.minecraftDispatcher` and `plugin.launch` use a test dispatcher, because no
 * Bukkit scheduler is available in unit tests.
 *
 * MCCoroutine creates this class by name, thus it must be public and have a
 * constructor without parameters.
 */
class FakeMinecraftDispatcher : MCCoroutine {
    override fun getCoroutineSession(plugin: Plugin): CoroutineSession = mock<CoroutineSession>().also {
        whenever(it.dispatcherMinecraft).thenReturn(current)
        whenever(it.scope).thenReturn(CoroutineScope(current))
    }

    override fun disable(plugin: Plugin) = Unit

    companion object {
        private lateinit var current: CoroutineContext

        fun install(dispatcher: CoroutineContext) {
            current = dispatcher
            MCCoroutine.Driver = FakeMinecraftDispatcher::class.java.name
            // MCCoroutine reads the driver only once for each JVM.
            check(mock<Plugin>().minecraftDispatcher === dispatcher) {
                "A test used MCCoroutine before it called install()"
            }
        }
    }
}
