package com.projectcitybuild.pcbridge.app.engine

import com.projectcitybuild.pcbridge.core.observability.errors.ErrorTracker
import com.projectcitybuild.pcbridge.core.observability.errors.SentryProvider
import com.projectcitybuild.pcbridge.core.outbox.services.ReliableEventOutbox
import com.projectcitybuild.pcbridge.platform.paper.scheduling.SpigotTimer
import com.projectcitybuild.pcbridge.platform.webserver.HttpServer
import com.projectcitybuild.pcbridge.runtime.discord.DiscordSend
import com.projectcitybuild.pcbridge.runtime.features.PaperFeatureRegistrar
import com.projectcitybuild.pcbridge.runtime.features.PaperFeatureRegistration
import com.projectcitybuild.pcbridge.runtime.integrations.PaperIntegration
import com.projectcitybuild.pcbridge.runtime.integrations.PaperIntegrationRegistrar
import com.projectcitybuild.pcbridge.runtime.lifecycle.BackgroundService
import com.projectcitybuild.pcbridge.runtime.lifecycle.EngineStateHandover
import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownAction
import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownReason
import com.projectcitybuild.pcbridge.runtime.lifecycle.StartReason
import com.projectcitybuild.pcbridge.runtime.lifecycle.StartStage
import com.projectcitybuild.pcbridge.runtime.remoteconfig.RemoteConfig
import com.projectcitybuild.pcbridge.runtime.state.handover.SessionHandover
import com.projectcitybuild.pcbridge.runtime.state.store.Store
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.testTimeSource
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.inOrder
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

@OptIn(ExperimentalCoroutinesApi::class)
class PCBridgeApplicationTest {
    @Test
    fun `startup failure is reported returned to caller and rolls back completed phases`() = runTest {
        val events = mutableListOf<String>()
        val action = mock<ShutdownAction>()
        val f = fixtures(
            shutdownActions = { listOf(action) },
            backgroundServices = listOf(FakeService("service", events)),
        )
        val failure = IllegalStateException("HTTP bind failed")
        doThrow(failure).whenever(f.httpServer).start()

        val thrown = try {
            f.application.start()
            null
        } catch (failure: Throwable) {
            failure
        }

        assertSame(failure, thrown)
        assertEquals(ApplicationState.FAILED, f.application.state)
        verify(f.errorTracker).reportSafely(failure)
        assertEquals(listOf("start service", "stop service", "finish service"), events)
        verify(f.reliableEventOutbox).stop()
        verify(action).onShutdown(ShutdownReason.SERVER_STOP)
        verify(f.integrationRegistrar).disable()
        verify(f.featureRegistrar).unregister()
        verify(f.store).persist()
    }

    @Test
    fun `shutdown stops the inputs first and closes the database last`() = runTest {
        val events = mutableListOf<String>()
        val f = fixtures(
            closePersistenceStore = { events.add("close database") },
            backgroundServices = listOf(
                FakeService("late", events, stage = StartStage.AFTER_HTTP_SERVER),
                FakeService("early", events),
            ),
        )
        doAnswer { events.add("stop http") }.whenever(f.httpServer).stop()
        whenever(f.reliableEventOutbox.stop()).doSuspendableAnswer { events += "stop outbox" }
        doAnswer { events.add("unregister listeners") }.whenever(f.featureRegistrar).unregister()
        whenever(f.store.persist()).doSuspendableAnswer { events += "persist store" }
        f.application.start()

        f.application.stop()

        fun assertBefore(
            first: String,
            second: String,
        ) {
            assertTrue(first in events && second in events, "$first, $second: $events")
            assertTrue(events.indexOf(first) < events.indexOf(second), "$first must be before $second: $events")
        }
        // Votes and webhooks go to the listeners and to the outbox.
        assertBefore("stop late", "stop outbox")
        assertBefore("stop late", "unregister listeners")
        assertBefore("stop http", "stop outbox")
        assertBefore("stop http", "unregister listeners")
        assertBefore("stop http", "stop early")
        // Listeners change the statistics and the store.
        assertBefore("unregister listeners", "finish early")
        assertBefore("unregister listeners", "persist store")
        // The outbox and the statistics write to the database.
        assertBefore("stop outbox", "close database")
        assertBefore("finish early", "close database")
    }

    @Test
    fun `database opens before the outbox starts and closes when startup fails`() = runTest {
        val events = mutableListOf<String>()
        val f = fixtures(
            openPersistenceStore = { events += "open database" },
            closePersistenceStore = { events += "close database" },
        )
        whenever(f.reliableEventOutbox.start()).doSuspendableAnswer { events += "start outbox" }
        doThrow(IllegalStateException("HTTP bind failed")).whenever(f.httpServer).start()
        assertEquals(emptyList<String>(), events)

        runCatching { f.application.start() }

        assertEquals(ApplicationState.FAILED, f.application.state)
        assertEquals(listOf("open database", "start outbox", "close database"), events)
    }

    @Test
    fun `a second stop does not repeat the cleanup`() = runTest {
        var databaseCloses = 0
        val f = fixtures(closePersistenceStore = { databaseCloses++ })
        f.application.start()

        f.application.stop()
        f.application.stop()

        assertEquals(ApplicationState.STOPPED, f.application.state)
        verify(f.store).persist()
        assertEquals(1, databaseCloses)
    }

    @Test
    fun `a cleanup step that hangs does not prevent the save of the state`() = runTest {
        var databaseClosed = false
        val events = mutableListOf<String>()
        val f = fixtures(
            closePersistenceStore = { databaseClosed = true },
            backgroundServices = listOf(FakeService("service", events)),
        )
        whenever(f.reliableEventOutbox.stop()).doSuspendableAnswer { awaitCancellation() }
        f.application.start()

        val failure = runCatching { f.application.stop() }.exceptionOrNull()

        assertNotNull(failure)
        assertEquals(ApplicationState.STOPPED, f.application.state)
        assertEquals(listOf("start service", "stop service", "finish service"), events)
        verify(f.store).persist()
        assertTrue(databaseClosed)
    }

    /**
     * If the store is not saved, the next engine reads old data in a hot reload.
     */
    @Test
    fun `slow services do not use the time that is necessary to save the state`() = runTest {
        val events = mutableListOf<String>()
        val slowServices = (1..8).map { index ->
            object : BackgroundService {
                override val priority = index

                override suspend fun start(reason: StartReason) = Unit

                override suspend fun stop(reason: ShutdownReason) {
                    events += "stop $index"
                    awaitCancellation()
                }

                override suspend fun onListenersStopped() {
                    delay(100.milliseconds)
                    events += "finish $index"
                }
            }
        }
        val f = fixtures(
            closePersistenceStore = { events += "close database" },
            backgroundServices = slowServices,
            timeSource = testTimeSource,
        )
        whenever(f.store.persist()).doSuspendableAnswer {
            delay(1.seconds)
            events += "persist store"
        }
        f.application.start()

        assertNotNull(runCatching { f.application.stop(ShutdownReason.ENGINE_SWAP) }.exceptionOrNull())

        assertEquals(
            (8 downTo 1).map { "stop $it" } + (1..8).map { "finish $it" } + listOf("persist store", "close database"),
            events,
        )
        // The loader waits 35 seconds for an engine when the plugin is disabled.
        assertTrue(currentTime < 35_000, "$currentTime ms")
    }

    @Test
    fun `the store closes after the last save, also when the save fails`() = runTest {
        val f = fixtures()
        whenever(f.store.persist()).doSuspendableAnswer { throw IllegalStateException("disk is full") }
        f.application.start()

        assertNotNull(runCatching { f.application.stop() }.exceptionOrNull())

        // The timer runs the autosave.
        val order = inOrder(f.timer, f.store)
        order.verify(f.timer).shutdownAndJoin()
        order.verify(f.store).persist()
        order.verify(f.store).close()
    }

    @Test
    fun `cancellation of the caller does not interrupt the shutdown`() = runTest {
        val outboxStopping = CompletableDeferred<Unit>()
        val outboxStopped = CompletableDeferred<Unit>()
        var persisted = false
        val f = fixtures()
        whenever(f.reliableEventOutbox.stop()).doSuspendableAnswer {
            outboxStopping.complete(Unit)
            outboxStopped.await()
        }
        whenever(f.store.persist()).doSuspendableAnswer {
            delay(1.seconds)
            persisted = true
        }
        f.application.start()
        val stop = launch { f.application.stop() }
        outboxStopping.await()

        stop.cancel()
        outboxStopped.complete(Unit)
        stop.join()

        assertTrue(stop.isCancelled)
        assertEquals(ApplicationState.STOPPED, f.application.state)
        assertTrue(persisted)
    }

    @Test
    fun `runs all shutdown actions before unregistering listeners when one action fails`() = runTest {
        val shutdownOrder = mutableListOf<String>()
        val firstAction = mock<ShutdownAction>()
        val secondAction = mock<ShutdownAction>()
        val f = fixtures(shutdownActions = { listOf(firstAction, secondAction) })
        val failure = IllegalStateException("connection cleanup failed")
        doAnswer {
            throw failure
        }.whenever(firstAction).onShutdown(any())
        doAnswer {
            shutdownOrder.add("other action")
            null
        }.whenever(secondAction).onShutdown(any())
        doAnswer {
            shutdownOrder.add("listeners")
            null
        }.whenever(f.featureRegistrar).unregister()
        f.application.start()

        val thrown = try {
            f.application.stop()
            null
        } catch (cleanupFailure: Throwable) {
            cleanupFailure
        }

        assertEquals(failure.message, thrown?.message)
        assertEquals(listOf("other action", "listeners"), shutdownOrder)
    }

    @Test
    fun `services start by stage and priority and stop in the opposite order`() = runTest {
        val events = mutableListOf<String>()
        val f = fixtures(
            backgroundServices = listOf(
                FakeService("votes", events, priority = 1, stage = StartStage.AFTER_HTTP_SERVER),
                FakeService("stats", events, priority = 20),
                FakeService("discord", events, priority = 10),
            ),
        )
        doAnswer { events.add("start http") }.whenever(f.httpServer).start()
        doAnswer { events.add("accept webhooks") }.whenever(f.httpServer).acceptIngress()
        doAnswer { events.add("stop http") }.whenever(f.httpServer).stop()

        f.application.start()
        assertEquals(
            listOf("start discord", "start stats", "start http", "start votes", "accept webhooks"),
            events,
        )

        events.clear()
        f.application.stop()
        assertEquals(
            listOf("stop votes", "stop http", "stop stats", "stop discord"),
            events.filter { it.startsWith("stop") },
        )
    }

    @Test
    fun `a service that cannot stop does not prevent the stop of other services`() = runTest {
        val events = mutableListOf<String>()
        val failure = IllegalStateException("stop failed")
        val f = fixtures(
            backgroundServices = listOf(
                FakeService("first", events, priority = 1),
                FakeService("second", events, priority = 2, stopFailure = failure),
            ),
        )
        f.application.start()

        val thrown = runCatching { f.application.stop() }.exceptionOrNull()

        assertEquals(failure.message, thrown?.message)
        assertTrue("stop first" in events, "$events")
        verify(f.store).persist()
    }

    @Test
    fun `features resolve after hydration and webhooks are accepted last`() = runTest {
        var configInitialized = false
        var storeHydrated = false
        var featuresResolved = false
        val f = fixtures(
            featureRegistrations = {
                assertTrue(configInitialized)
                assertTrue(storeHydrated)
                featuresResolved = true
                emptyList()
            },
            integrations = {
                assertTrue(featuresResolved)
                emptyList()
            },
        )
        doAnswer {
            configInitialized = true
            null
        }.whenever(f.remoteConfig).initialize()
        doAnswer {
            storeHydrated = true
            null
        }.whenever(f.store).hydrate()

        f.application.start()

        assertTrue(featuresResolved)
        // A webhook needs the listeners, the integrations and the resumed sessions.
        val order = inOrder(f.featureRegistrar, f.integrationRegistrar, f.sessionHandover, f.httpServer)
        order.verify(f.featureRegistrar).register(emptyList())
        order.verify(f.integrationRegistrar).enable(emptyList())
        order.verify(f.sessionHandover).resume()
        order.verify(f.httpServer).acceptIngress()
    }

    @Test
    fun `start without handover resumes no sessions and tells the services about the server start`() = runTest {
        val service = FakeService("service", mutableListOf())
        val f = fixtures(backgroundServices = listOf(service))

        f.application.start()

        verify(f.sessionHandover).restore(null)
        assertEquals(StartReason.SERVER_START, service.startReason)
    }

    @Test
    fun `start with handover resumes sessions after integrations and tells the services about the swap`() = runTest {
        val service = FakeService("service", mutableListOf())
        val f = fixtures(backgroundServices = listOf(service))

        f.application.start(ApplicationHandover(sessions = "exported"))

        val order = inOrder(f.featureRegistrar, f.integrationRegistrar, f.sessionHandover)
        // The listeners need the sessions of players who leave during the start.
        order.verify(f.sessionHandover).restore("exported")
        order.verify(f.featureRegistrar).register(any())
        order.verify(f.integrationRegistrar).enable(any())
        order.verify(f.sessionHandover).resume()
        assertEquals(StartReason.ENGINE_SWAP, service.startReason)
    }

    @Test
    fun `stop gives the shutdown reason to each shutdown action and service`() = runTest {
        val action = mock<ShutdownAction>()
        val service = FakeService("service", mutableListOf())
        val f = fixtures(shutdownActions = { listOf(action) }, backgroundServices = listOf(service))
        f.application.start()

        f.application.stop(ShutdownReason.ENGINE_SWAP)

        verify(action).onShutdown(ShutdownReason.ENGINE_SWAP)
        verify(action, never()).onShutdown(ShutdownReason.SERVER_STOP)
        assertEquals(ShutdownReason.ENGINE_SWAP, service.stopReason)
    }

    @Test
    fun `failed start with handover does not end player sessions`() = runTest {
        val action = mock<ShutdownAction>()
        val f = fixtures(shutdownActions = { listOf(action) })
        doThrow(IllegalStateException("HTTP bind failed")).whenever(f.httpServer).start()

        runCatching { f.application.start(ApplicationHandover(sessions = "exported")) }

        verify(action).onShutdown(ShutdownReason.ENGINE_SWAP)
        verify(action, never()).onShutdown(ShutdownReason.SERVER_STOP)
    }

    @Test
    fun `start restores handover states before features register`() = runTest {
        val events = mutableListOf<String>()
        val handover = FakeStateHandover("feature.v1", events)
        val f = fixtures(stateHandovers = { listOf(handover) })
        doAnswer {
            events.add("register")
            null
        }.whenever(f.featureRegistrar).register(any())

        f.application.start(
            ApplicationHandover(sessions = null, states = mapOf("feature.v1" to "saved", "removed.v1" to "old")),
        )

        assertEquals(listOf("restore:saved", "register"), events)
        assertEquals(ApplicationState.RUNNING, f.application.state)
    }

    @Test
    fun `a state that cannot be restored does not stop the start`() = runTest {
        val failing = object : EngineStateHandover {
            override val handoverKey = "broken.v1"

            override fun exportState(): String? = null

            override suspend fun restoreState(state: String) = throw IllegalStateException("bad state")
        }
        val f = fixtures(stateHandovers = { listOf(failing) })

        f.application.start(ApplicationHandover(sessions = null, states = mapOf("broken.v1" to "x")))

        assertEquals(ApplicationState.RUNNING, f.application.state)
        verify(f.errorTracker).reportSafely(any())
    }

    @Test
    fun `swap completes the work in progress, then exports the states, then shuts down`() = runTest {
        val events = mutableListOf<String>()
        val action = ShutdownAction { events.add("shutdown") }
        val f = fixtures(
            shutdownActions = { listOf(action) },
            stateHandovers = {
                listOf(
                    FakeStateHandover("unsent.v1", events, exportsAfterShutdown = true),
                    FakeStateHandover("feature.v1", events),
                )
            },
            awaitWorkInProgress = { events.add("work") },
        )
        f.application.start()

        f.application.stop(ShutdownReason.ENGINE_SWAP)

        assertEquals(listOf("work", "export:feature.v1", "shutdown", "export:unsent.v1"), events)
        assertEquals(mapOf("feature.v1" to "exported", "unsent.v1" to "exported"), f.application.handover(received = null).states)
    }

    @Test
    fun `server stop does not export states`() = runTest {
        val events = mutableListOf<String>()
        val f = fixtures(stateHandovers = { listOf(FakeStateHandover("feature.v1", events)) })
        f.application.start()

        f.application.stop(ShutdownReason.SERVER_STOP)

        assertEquals(emptyList<String>(), events)
        assertEquals(emptyMap<String, String>(), f.application.handover(received = null).states)
    }

    @Test
    fun `an engine that fails before it restores the sessions gives the data that it received`() = runTest {
        val f = fixtures(openPersistenceStore = { throw IllegalStateException("database is locked") })
        whenever(f.sessionHandover.export()).thenReturn("empty")
        val received = ApplicationHandover(sessions = "exported", states = mapOf("feature.v1" to "saved"))

        runCatching { f.application.start(received) }
        f.application.stop(ShutdownReason.ENGINE_SWAP)

        assertEquals(received, f.application.handover(received))
    }

    /**
     * The failed engine ends the sessions of players who left. The next engine
     * must not end them again.
     */
    @Test
    fun `an engine that fails after it restored the sessions gives its own sessions`() = runTest {
        val f = fixtures()
        doThrow(IllegalStateException("HTTP bind failed")).whenever(f.httpServer).start()
        whenever(f.sessionHandover.export()).thenReturn("changed")
        val received = ApplicationHandover(sessions = "exported", states = mapOf("feature.v1" to "saved"))

        runCatching { f.application.start(received) }
        f.application.stop(ShutdownReason.ENGINE_SWAP)

        assertEquals(received.copy(sessions = "changed"), f.application.handover(received))
    }

    private class FakeService(
        private val name: String,
        private val events: MutableList<String>,
        override val priority: Int = 0,
        override val stage: StartStage = StartStage.BEFORE_HTTP_SERVER,
        private val startFailure: Throwable? = null,
        private val stopFailure: Throwable? = null,
    ) : BackgroundService {
        var startReason: StartReason? = null
            private set
        var stopReason: ShutdownReason? = null
            private set

        override suspend fun start(reason: StartReason) {
            startReason = reason
            events += "start $name"
            startFailure?.let { throw it }
        }

        override suspend fun stop(reason: ShutdownReason) {
            stopReason = reason
            events += "stop $name"
            stopFailure?.let { throw it }
        }

        override suspend fun onListenersStopped() {
            events += "finish $name"
        }
    }

    private class FakeStateHandover(
        override val handoverKey: String,
        private val events: MutableList<String>,
        override val exportsAfterShutdown: Boolean = false,
    ) : EngineStateHandover {
        override fun exportState(): String {
            events.add("export:$handoverKey")
            return "exported"
        }

        override suspend fun restoreState(state: String) {
            events.add("restore:$state")
        }
    }

    @Test
    fun `cleanup continues after server stop fails`() = runTest {
        val f = fixtures()
        val failure = IllegalStateException("server stop failed")
        val cleanupEvents = mutableListOf<String>()
        doAnswer {
            cleanupEvents.add("reported")
            null
        }.whenever(f.errorTracker).reportSafely(any())
        doAnswer {
            cleanupEvents.add("closed")
            null
        }.whenever(f.sentryProvider).close()
        f.application.start()
        doThrow(failure).whenever(f.httpServer).stop()

        val thrown = try {
            f.application.stop()
            null
        } catch (stopFailure: Throwable) {
            stopFailure
        }

        assertEquals(failure.message, thrown?.message)
        assertEquals(ApplicationState.STOPPED, f.application.state)
        verify(f.timer).shutdownAndJoin()
        verify(f.store).persist()
        assertEquals(listOf("reported", "closed"), cleanupEvents)
        val reportedFailure = argumentCaptor<Throwable>()
        verify(f.errorTracker).reportSafely(reportedFailure.capture())
        assertEquals(failure.message, reportedFailure.firstValue.message)
        verify(f.sentryProvider).close()
    }

    @Test
    fun `stop is safe before startup and can be repeated`() = runTest {
        val f = fixtures()

        f.application.stop()
        f.application.stop()

        assertEquals(ApplicationState.STOPPED, f.application.state)
        verify(f.store, never()).persist()
        verify(f.timer).shutdownAndJoin()
    }

    @Test
    fun `configuration startup failure is not persisted and cancellation is preserved`() = runTest {
        val f = fixtures()
        val cancellation = CancellationException("startup cancelled")
        doThrow(cancellation).whenever(f.remoteConfig).initialize()

        val thrown = try {
            f.application.start()
            null
        } catch (failure: Throwable) {
            failure
        }

        assertSame(cancellation, thrown)
        assertEquals(ApplicationState.FAILED, f.application.state)
        verify(f.errorTracker, never()).reportSafely(cancellation)
        verify(f.store, never()).persist()
    }

    @Test
    fun `feature registration failure unwinds the hydrated application`() = runTest {
        val failure = IllegalStateException("registration failed")
        val f = fixtures(featureRegistrations = { throw failure })

        val thrown = try {
            f.application.start()
            null
        } catch (caught: Throwable) {
            caught
        }

        assertSame(failure, thrown)
        verify(f.featureRegistrar, never()).register(emptyList())
        verify(f.featureRegistrar).unregister()
        verify(f.store).persist()
        verify(f.integrationRegistrar, never()).enable(emptyList())
        verify(f.httpServer, never()).start()
    }

    @Test
    fun `background service startup failure stops the services and disables activated integrations`() = runTest {
        val failure = IllegalStateException("service startup failed")
        val events = mutableListOf<String>()
        val f = fixtures(
            backgroundServices = listOf(
                FakeService("first", events, priority = 1),
                FakeService("second", events, priority = 2, startFailure = failure),
            ),
        )

        val thrown = try {
            f.application.start()
            null
        } catch (caught: Throwable) {
            caught
        }

        assertSame(failure, thrown)
        assertEquals(listOf("stop second", "stop first"), events.filter { it.startsWith("stop") })
        verify(f.integrationRegistrar).disable()
        verify(f.featureRegistrar).unregister()
        verify(f.store).persist()
        verify(f.httpServer, never()).start()
    }

    private fun fixtures(
        featureRegistrations: () -> List<PaperFeatureRegistration> = { emptyList() },
        integrations: () -> List<PaperIntegration> = { emptyList() },
        shutdownActions: () -> List<ShutdownAction> = { emptyList() },
        backgroundServices: List<BackgroundService> = emptyList(),
        stateHandovers: () -> List<EngineStateHandover> = { emptyList() },
        openPersistenceStore: suspend () -> Unit = {},
        closePersistenceStore: () -> Unit = {},
        timeSource: TimeSource = TimeSource.Monotonic,
        awaitWorkInProgress: suspend (Duration) -> Unit = {},
    ): Fixtures {
        val errorTracker = mock<ErrorTracker>()
        val sentryProvider = mock<SentryProvider>()
        val remoteConfig = mock<RemoteConfig>()
        val store = mock<Store>()
        val featureRegistrar = mock<PaperFeatureRegistrar>()
        val integrationRegistrar = mock<PaperIntegrationRegistrar>()
        val reliableEventOutbox = mock<ReliableEventOutbox>()
        val discordSend = mock<DiscordSend>()
        val httpServer = mock<HttpServer>()
        val timer = mock<SpigotTimer>()
        val sessionHandover = mock<SessionHandover>()
        val application = PCBridgeApplication(
            errorTracker = errorTracker,
            sentryProvider = sentryProvider,
            remoteConfig = remoteConfig,
            store = store,
            shutdownActions = shutdownActions,
            featureRegistrar = featureRegistrar,
            featureRegistrations = featureRegistrations,
            integrationRegistrar = integrationRegistrar,
            integrations = integrations,
            backgroundServices = backgroundServices,
            sessionHandover = sessionHandover,
            reliableEventOutbox = reliableEventOutbox,
            openPersistenceStore = openPersistenceStore,
            closePersistenceStore = closePersistenceStore,
            discordSend = discordSend,
            httpServer = httpServer,
            timer = timer,
            stateHandovers = stateHandovers,
            awaitWorkInProgress = awaitWorkInProgress,
            timeSource = timeSource,
        )
        return Fixtures(
            application,
            errorTracker,
            sentryProvider,
            remoteConfig,
            store,
            featureRegistrar,
            integrationRegistrar,
            reliableEventOutbox,
            httpServer,
            timer,
            sessionHandover,
        )
    }

    private data class Fixtures(
        val application: PCBridgeApplication,
        val errorTracker: ErrorTracker,
        val sentryProvider: SentryProvider,
        val remoteConfig: RemoteConfig,
        val store: Store,
        val featureRegistrar: PaperFeatureRegistrar,
        val integrationRegistrar: PaperIntegrationRegistrar,
        val reliableEventOutbox: ReliableEventOutbox,
        val httpServer: HttpServer,
        val timer: SpigotTimer,
        val sessionHandover: SessionHandover,
    )
}
