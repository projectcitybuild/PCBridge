package com.projectcitybuild.pcbridge.app.paperplugin.engine

import com.mojang.brigadier.Command
import com.mojang.brigadier.CommandDispatcher
import com.projectcitybuild.pcbridge.app.engineapi.EngineCommand
import com.projectcitybuild.pcbridge.app.engineapi.EngineHandover
import com.projectcitybuild.pcbridge.app.engineapi.PreparedEngine
import com.projectcitybuild.pcbridge.app.engineapi.StopReason
import com.projectcitybuild.pcbridge.app.paperplugin.commands.CommandMirror
import com.projectcitybuild.pcbridge.app.paperplugin.commands.MirroredCommand
import com.projectcitybuild.pcbridge.app.paperplugin.commands.literal
import com.projectcitybuild.pcbridge.app.paperplugin.commands.toEngineCommand
import io.papermc.paper.command.brigadier.CommandSourceStack
import kotlinx.coroutines.test.runTest
import net.kyori.adventure.text.Component
import org.bukkit.command.CommandSender
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import java.util.logging.Logger

class EngineRuntimeTest {
    private val events = mutableListOf<String>()
    private val source = mock<CommandSourceStack> {
        on { sender } doReturn mock<CommandSender>()
    }

    private inner class FakeEngine(
        override val label: String,
        private val startFailure: Throwable? = null,
        withExtraCommand: Boolean = false,
    ) : LoadedEngine,
        PreparedEngine {
        override val prepared: PreparedEngine = this

        override val commands: List<EngineCommand> = buildList {
            add(
                literal("ping")
                    .executes {
                        events.add("$label:ping")
                        Command.SINGLE_SUCCESS
                    }.toEngineCommand(),
            )
            if (withExtraCommand) {
                add(literal("extra").executes { Command.SINGLE_SUCCESS }.toEngineCommand())
            }
        }

        override suspend fun start(handover: EngineHandover?) {
            events.add("$label:start" + (handover?.let { "(${it.values["sessions"]})" } ?: ""))
            startFailure?.let { throw it }
        }

        override suspend fun stop(reason: StopReason) {
            events.add("$label:stop" + if (reason == StopReason.SWAP) "(swap)" else "")
        }

        override fun handover() = EngineHandover(mapOf("sessions" to "from-$label"))

        override fun discard() {
            events.add("$label:discard")
        }

        override fun closeClassLoader() {
            events.add("$label:closeClassLoader")
        }

        override fun deleteFiles() {
            events.add("$label:deleteFiles")
        }
    }

    private inner class FakeProvider : EngineProvider {
        val newest = ArrayDeque<() -> LoadedEngine>()
        var reloaded: (LoadedEngine) -> LoadedEngine = { error("Unexpected reload of ${it.label}") }

        override fun cleanUp() {
            events.add("cleanUp")
        }

        override suspend fun loadNewest(): LoadedEngine = newest.removeFirst().invoke()

        override suspend fun reload(engine: LoadedEngine): LoadedEngine {
            events.add("reload:${engine.label}")
            return reloaded(engine)
        }
    }

    private inner class FakeHooks : EngineServerHooks {
        override fun reset() {
            events.add("hooks:reset")
        }

        override fun refreshCommands() {
            events.add("hooks:refresh")
        }
    }

    private val provider = FakeProvider()
    private val mirror = CommandMirror(
        isEngineClass = { false },
        unavailableMessage = { Component.text("unavailable") },
    )
    private val runtime = EngineRuntime(
        provider = provider,
        mirror = mirror,
        serverHooks = FakeHooks(),
        logger = Logger.getAnonymousLogger().apply { useParentHandlers = false },
    )
    private val dispatcher = CommandDispatcher<CommandSourceStack>()

    private suspend fun enableWith(engine: FakeEngine): List<MirroredCommand> {
        provider.newest.add { engine }
        var registered = emptyList<MirroredCommand>()
        runtime.enable { commands ->
            registered = commands
            commands.forEach { dispatcher.root.addChild(it.node) }
        }
        events.clear()
        return registered
    }

    @Test
    fun `enable registers the commands, then starts the engine`() = runTest {
        provider.newest.add { FakeEngine("v1") }

        var registered = emptyList<MirroredCommand>()
        runtime.enable { commands ->
            events.add("register")
            registered = commands
        }

        assertEquals(listOf("cleanUp", "register", "v1:start"), events)
        assertEquals(listOf("ping"), registered.map { it.node.literal })
        assertTrue(mirror.isBound)
    }

    @Test
    fun `enable stops and unloads an engine that does not start`() = runTest {
        val failure = IllegalStateException("bind failed")
        provider.newest.add { FakeEngine("v1", startFailure = failure) }

        val thrown = assertThrows<IllegalStateException> { runtime.enable { } }

        assertSame(failure, thrown)
        assertEquals(
            listOf("cleanUp", "v1:start", "v1:stop", "v1:closeClassLoader", "v1:deleteFiles"),
            events,
        )
        assertFalse(mirror.isBound)
    }

    @Test
    fun `hot reload swaps the engine in order`() = runTest {
        enableWith(FakeEngine("v1"))
        provider.newest.add { FakeEngine("v2") }

        val result = runtime.hotReload()

        assertEquals(HotReloadResult.Swapped("v2", stopFailure = null), result)
        assertEquals(
            listOf(
                "v1:stop(swap)",
                "v1:closeClassLoader",
                "hooks:reset",
                "v2:start(from-v1)",
                "v1:deleteFiles",
                "hooks:refresh",
            ),
            events,
        )

        events.clear()
        dispatcher.execute("ping", source)
        assertEquals(listOf("v2:ping"), events)
    }

    @Test
    fun `hot reload continues when the old engine does not stop cleanly`() = runTest {
        val stopFailure = IllegalStateException("stop failed")
        val old = object : LoadedEngine by FakeEngine("v1") {
            override val prepared: PreparedEngine = object : PreparedEngine by FakeEngine("v1") {
                override suspend fun stop(reason: StopReason) = throw stopFailure
            }
        }
        provider.newest.add { old }
        runtime.enable { }
        provider.newest.add { FakeEngine("v2") }

        val result = runtime.hotReload()

        assertEquals(HotReloadResult.Swapped("v2", stopFailure = stopFailure), result)
    }

    @Test
    fun `hot reload refuses an engine with a different command tree`() = runTest {
        enableWith(FakeEngine("v1"))
        provider.newest.add { FakeEngine("v2", withExtraCommand = true) }

        val result = runtime.hotReload()

        assertTrue(result is HotReloadResult.CommandsChanged)
        assertEquals(listOf("/extra [executes]"), (result as HotReloadResult.CommandsChanged).diff.added)
        assertEquals(listOf("v2:discard", "v2:closeClassLoader", "v2:deleteFiles"), events)

        events.clear()
        dispatcher.execute("ping", source)
        assertEquals(listOf("v1:ping"), events)
    }

    @Test
    fun `hot reload keeps the old engine when the new engine does not load`() = runTest {
        enableWith(FakeEngine("v1"))
        val failure = EngineNotFoundException("No engine JAR")
        provider.newest.add { throw failure }

        val result = runtime.hotReload()

        assertEquals(HotReloadResult.LoadFailed(failure), result)
        assertTrue(events.isEmpty())

        dispatcher.execute("ping", source)
        assertEquals(listOf("v1:ping"), events)
    }

    @Test
    fun `hot reload rolls back when the new engine does not start`() = runTest {
        val old = FakeEngine("v1")
        enableWith(old)
        val failure = IllegalStateException("port in use")
        provider.newest.add { FakeEngine("v2", startFailure = failure) }
        provider.reloaded = { FakeEngine("v1-restored") }

        val result = runtime.hotReload()

        assertEquals(HotReloadResult.RolledBack("v1", failure), result)
        assertEquals(
            listOf(
                "v1:stop(swap)",
                "v1:closeClassLoader",
                "hooks:reset",
                "v2:start(from-v1)",
                "v2:stop(swap)",
                "v2:closeClassLoader",
                "v2:deleteFiles",
                "hooks:reset",
                "reload:v1",
                "v1-restored:start(from-v1)",
                "v1:deleteFiles",
                "hooks:refresh",
            ),
            events,
        )

        events.clear()
        dispatcher.execute("ping", source)
        assertEquals(listOf("v1-restored:ping"), events)
    }

    @Test
    fun `hot reload leaves no engine active when the rollback does not start`() = runTest {
        enableWith(FakeEngine("v1"))
        val failure = IllegalStateException("port in use")
        provider.newest.add { FakeEngine("v2", startFailure = failure) }
        provider.reloaded = { FakeEngine("v1-restored", startFailure = IllegalStateException("still in use")) }

        val result = runtime.hotReload()

        assertEquals(HotReloadResult.NoEngineActive(failure), result)
        assertEquals(1, failure.suppressed.size)
        assertFalse(mirror.isBound)

        events.clear()
        assertEquals(0, dispatcher.execute("ping", source))
        assertTrue(events.isEmpty())
    }

    @Test
    fun `hot reload after a failed rollback can make an engine active again`() = runTest {
        enableWith(FakeEngine("v1"))
        provider.newest.add { FakeEngine("v2", startFailure = IllegalStateException("v2")) }
        provider.reloaded = { FakeEngine("v1-restored", startFailure = IllegalStateException("v1")) }
        runtime.hotReload()
        assertFalse(runtime.isEngineActive)
        provider.newest.add { FakeEngine("v3") }
        events.clear()

        val result = runtime.hotReload()

        assertEquals(HotReloadResult.Swapped("v3", stopFailure = null), result)
        // The sessions of v1 are kept until an engine starts.
        assertTrue("v3:start(from-v1)" in events)
        assertTrue(runtime.isEngineActive)
        events.clear()
        dispatcher.execute("ping", source)
        assertEquals(listOf("v3:ping"), events)
    }

    @Test
    fun `disable stops and unloads the active engine`() = runTest {
        enableWith(FakeEngine("v1"))

        runtime.disable()

        assertEquals(listOf("v1:stop", "v1:closeClassLoader", "v1:deleteFiles"), events)
        assertFalse(mirror.isBound)
        assertFalse(runtime.isEngineActive)
    }

    @Test
    fun `enable starts the first engine without a handover`() = runTest {
        provider.newest.add { FakeEngine("v1") }

        runtime.enable { }

        assertTrue("v1:start" in events)
        assertTrue(runtime.isEngineActive)
    }

    @Test
    fun `hot reload gives an empty handover when the old engine cannot give one`() = runTest {
        val old = object : LoadedEngine by FakeEngine("v1") {
            override val prepared: PreparedEngine = object : PreparedEngine by FakeEngine("v1") {
                override fun handover(): EngineHandover = throw IllegalStateException("broken")
            }
        }
        provider.newest.add { old }
        runtime.enable { }
        provider.newest.add { FakeEngine("v2") }
        events.clear()

        val result = runtime.hotReload()

        assertEquals(HotReloadResult.Swapped("v2", stopFailure = null), result)
        assertTrue("v2:start(null)" in events)
    }
}
