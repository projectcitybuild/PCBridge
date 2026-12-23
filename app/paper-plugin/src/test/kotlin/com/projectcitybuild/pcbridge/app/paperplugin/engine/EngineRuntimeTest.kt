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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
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
import org.mockito.kotlin.verify
import java.util.logging.Logger
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

@OptIn(ExperimentalCoroutinesApi::class)
class EngineRuntimeTest {
    private val events = mutableListOf<String>()
    private val sender = mock<CommandSender>()
    private val source = mock<CommandSourceStack> {
        on { getSender() } doReturn sender
    }

    private inner class FakeEngine(
        override val label: String,
        private val startFailure: Throwable? = null,
        private val changesSessionsBeforeFailure: Boolean = false,
        withExtraCommand: Boolean = false,
        private val whileStarting: suspend () -> Unit = {},
        private val whileStopping: suspend () -> Unit = {},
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

        private var unusedHandover: EngineHandover? = null

        override suspend fun start(handover: EngineHandover?) {
            if (startFailure != null && !changesSessionsBeforeFailure) unusedHandover = handover
            events.add("$label:start" + (handover?.let { "(${it.values["sessions"]})" } ?: ""))
            whileStarting()
            startFailure?.let { throw it }
        }

        override suspend fun stop(reason: StopReason) {
            events.add("$label:stop" + if (reason == StopReason.SWAP) "(swap)" else "")
            whileStopping()
        }

        override fun handover() = unusedHandover ?: EngineHandover(mapOf("sessions" to "from-$label"))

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
        val leaked = mutableListOf<String>()
        var reloaded: (LoadedEngine) -> LoadedEngine = { error("Unexpected reload of ${it.label}") }

        override fun cleanUp() {
            events.add("cleanUp")
        }

        override suspend fun loadNewest(): LoadedEngine = newest.removeFirst().invoke()

        override suspend fun reload(engine: LoadedEngine): LoadedEngine {
            events.add("reload:${engine.label}")
            return reloaded(engine)
        }

        override fun leakedEngines() = leaked.toList()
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
    private val timeSource = TestTimeSource()
    private val retainedResources = RetainedResourceStore(Logger.getAnonymousLogger())
    private val runtime = EngineRuntime(
        provider = provider,
        mirror = mirror,
        serverHooks = FakeHooks(),
        retainedResources = retainedResources,
        logger = Logger.getAnonymousLogger().apply { useParentHandlers = false },
        timeSource = timeSource,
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
        assertTrue(runtime.isEngineActive)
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
                "hooks:reset",
                "v2:start(from-v1)",
                "hooks:refresh",
                "v1:closeClassLoader",
                "v1:deleteFiles",
            ),
            events,
        )

        events.clear()
        dispatcher.execute("ping", source)
        assertEquals(listOf("v2:ping"), events)
    }

    /**
     * A resource that stays open after the swap, for example a port, would
     * accept clients that no engine answers.
     */
    @Test
    fun `hot reload closes a resource of the old engine only if the new engine does not take it`() = runTest {
        val closed = mutableListOf<String>()
        enableWith(
            FakeEngine(
                "v1",
                whileStopping = {
                    listOf("taken", "unused").forEach { retainedResources.retain(it) { closed.add(it) } }
                },
            ),
        )
        provider.newest.add { FakeEngine("v2", whileStarting = { retainedResources.take("taken") }) }

        runtime.hotReload()

        assertEquals(listOf("unused"), closed)
    }

    @Test
    fun `hot reload tells how long no engine was active`() = runTest {
        enableWith(FakeEngine("v1", whileStopping = { timeSource += 2.seconds }))
        provider.newest.add {
            // The old engine is active while the loader loads the new engine.
            timeSource += 10.seconds
            FakeEngine("v2", whileStarting = { timeSource += 3.seconds })
        }

        val result = runtime.hotReload()

        assertEquals(HotReloadResult.Swapped("v2", stopFailure = null, interruption = 5.seconds), result)
    }

    @Test
    fun `hot reload tells how many earlier engines the garbage collection did not remove`() = runTest {
        enableWith(FakeEngine("v3"))
        provider.leaked.addAll(listOf("v1", "v2"))
        provider.newest.add { FakeEngine("v4") }

        val result = runtime.hotReload()

        assertEquals(HotReloadResult.Swapped("v4", stopFailure = null, leakedEngines = 2), result)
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
        assertTrue((result as HotReloadResult.CommandsChanged).diff.added.single().startsWith("/extra"))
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
                "hooks:reset",
                "v2:start(from-v1)",
                "v2:stop(swap)",
                "hooks:reset",
                "reload:v1",
                "v1-restored:start(from-v1)",
                "hooks:refresh",
                "v2:closeClassLoader",
                "v2:deleteFiles",
                "v1:closeClassLoader",
                "v1:deleteFiles",
            ),
            events,
        )

        events.clear()
        dispatcher.execute("ping", source)
        assertEquals(listOf("v1-restored:ping"), events)
    }

    @Test
    fun `rollback uses the sessions that the failed engine changed`() = runTest {
        enableWith(FakeEngine("v1"))
        provider.newest.add {
            FakeEngine("v2", startFailure = IllegalStateException("port in use"), changesSessionsBeforeFailure = true)
        }
        provider.reloaded = { FakeEngine("v1-restored") }

        runtime.hotReload()

        assertTrue("v1-restored:start(from-v2)" in events, "$events")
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
        // No engine uses these files, thus unload all three engines.
        listOf("v1", "v2", "v1-restored").forEach { label ->
            assertEquals(1, events.count { it == "$label:closeClassLoader" }, label)
            assertEquals(1, events.count { it == "$label:deleteFiles" }, label)
        }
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

    @Test
    fun `a second hot reload is refused while a hot reload is in progress`() = runTest {
        val allowStart = CompletableDeferred<Unit>()
        enableWith(FakeEngine("v1"))
        provider.newest.add { FakeEngine("v2", whileStarting = { allowStart.await() }) }
        provider.newest.add { FakeEngine("v3") }
        val first = async { runtime.hotReload() }
        runCurrent()

        val second = runtime.hotReload()
        allowStart.complete(Unit)

        assertEquals(HotReloadResult.InProgress, second)
        assertEquals(HotReloadResult.Swapped("v2", stopFailure = null), first.await())
        assertTrue(events.none { it.startsWith("v3") })
    }

    @Test
    fun `commands do not run until the new engine started`() = runTest {
        val allowStart = CompletableDeferred<Unit>()
        enableWith(FakeEngine("v1"))
        provider.newest.add { FakeEngine("v2", whileStarting = { allowStart.await() }) }
        val reload = launch { runtime.hotReload() }
        runCurrent()

        val resultDuringStart = dispatcher.execute("ping", source)
        allowStart.complete(Unit)
        reload.join()
        dispatcher.execute("ping", source)

        assertEquals(0, resultDuringStart)
        verify(sender).sendMessage(Component.text("unavailable"))
        assertEquals(1, events.count { it.endsWith(":ping") }, "$events")
        assertTrue("v2:ping" in events)
    }

    @Test
    fun `cancellation of a hot reload does not leave the server without an engine`() = runTest {
        val allowStop = CompletableDeferred<Unit>()
        enableWith(FakeEngine("v1", whileStopping = { allowStop.await() }))
        provider.newest.add { FakeEngine("v2", whileStarting = { delay(1.seconds) }) }
        val reload = launch { runtime.hotReload() }
        runCurrent()
        reload.cancel()
        allowStop.complete(Unit)
        reload.join()

        assertTrue(runtime.isEngineActive)
        events.clear()
        dispatcher.execute("ping", source)
        assertEquals(listOf("v2:ping"), events)
    }

    @Test
    fun `disable stops an engine that a hot reload is starting`() = runTest {
        val allowStart = CompletableDeferred<Unit>()
        enableWith(FakeEngine("v1"))
        provider.newest.add { FakeEngine("v2", whileStarting = { allowStart.await() }) }
        val reload = launch { runtime.hotReload() }
        runCurrent()

        runtime.disable()
        val eventsAfterDisable = events.toList()
        // The reload cannot be cancelled. Complete it before the assertions.
        allowStart.complete(Unit)
        reload.join()

        assertTrue("v2:stop" in eventsAfterDisable)
        assertTrue("v2:closeClassLoader" in eventsAfterDisable)
    }

    @Test
    fun `disable waits for the old engine to stop and does not start the new engine`() = runTest {
        val allowStop = CompletableDeferred<Unit>()
        enableWith(FakeEngine("v1", whileStopping = { allowStop.await() }))
        provider.newest.add { FakeEngine("v2") }
        val reload = launch { runtime.hotReload() }
        runCurrent()

        val disable = launch { runtime.disable() }
        runCurrent()
        val returnedEarly = disable.isCompleted
        allowStop.complete(Unit)
        reload.join()
        disable.join()

        assertFalse(returnedEarly)
        assertFalse(runtime.isEngineActive)
        assertFalse(events.any { it.startsWith("v2:start") })
        assertTrue(listOf("v1:closeClassLoader", "v1:deleteFiles", "v2:discard", "v2:deleteFiles").all { it in events })
    }

    @Test
    fun `disable does not wait forever for an old engine that does not stop`() = runTest {
        val allowStop = CompletableDeferred<Unit>()
        enableWith(FakeEngine("v1", whileStopping = { allowStop.await() }))
        provider.newest.add { FakeEngine("v2") }
        val reload = launch { runtime.hotReload() }
        runCurrent()

        runtime.disable()

        allowStop.complete(Unit)
        reload.join()
        assertFalse(runtime.isEngineActive)
    }

    @Test
    fun `an engine that completes its start after disable does not become active`() = runTest {
        val allowStart = CompletableDeferred<Unit>()
        enableWith(FakeEngine("v1"))
        provider.newest.add { FakeEngine("v2", whileStarting = { allowStart.await() }) }
        val reload = launch { runtime.hotReload() }
        runCurrent()

        runtime.disable()
        allowStart.complete(Unit)
        reload.join()

        assertFalse(runtime.isEngineActive)
    }

    @Test
    fun `an engine that fails its start after disable does not cause a rollback`() = runTest {
        val allowStart = CompletableDeferred<Unit>()
        enableWith(FakeEngine("v1"))
        provider.newest.add {
            FakeEngine(
                "v2",
                startFailure = IllegalStateException("plugin is disabled"),
                whileStarting = { allowStart.await() },
            )
        }
        provider.reloaded = { FakeEngine("v1-restored") }
        val reload = launch { runtime.hotReload() }
        runCurrent()

        runtime.disable()
        allowStart.complete(Unit)
        reload.join()

        assertFalse(runtime.isEngineActive)
        assertFalse("reload:v1" in events)
    }
}
