package com.projectcitybuild.pcbridge.app.engine

import com.projectcitybuild.pcbridge.core.discord.DiscordSend
import com.projectcitybuild.pcbridge.core.observability.errors.ErrorTracker
import com.projectcitybuild.pcbridge.core.observability.errors.SentryProvider
import com.projectcitybuild.pcbridge.core.outbox.services.ReliableEventOutbox
import com.projectcitybuild.pcbridge.features.stats.domain.StatsCollector
import com.projectcitybuild.pcbridge.features.votes.domain.services.VoteServer
import com.projectcitybuild.pcbridge.platform.paper.scheduling.SpigotTimer
import com.projectcitybuild.pcbridge.platform.webserver.HttpServer
import com.projectcitybuild.pcbridge.runtime.connection.OnlinePlayersReporter
import com.projectcitybuild.pcbridge.runtime.discord.DiscordBridgeLifecycle
import com.projectcitybuild.pcbridge.runtime.features.PaperFeatureRegistrar
import com.projectcitybuild.pcbridge.runtime.features.PaperFeatureRegistration
import com.projectcitybuild.pcbridge.runtime.integrations.PaperIntegration
import com.projectcitybuild.pcbridge.runtime.integrations.PaperIntegrationRegistrar
import com.projectcitybuild.pcbridge.runtime.lifecycle.EngineStateHandover
import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownAction
import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownReason
import com.projectcitybuild.pcbridge.runtime.remoteconfig.RemoteConfig
import com.projectcitybuild.pcbridge.runtime.state.handover.SessionHandover
import com.projectcitybuild.pcbridge.runtime.state.store.Store
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.InOrder
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.inOrder
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

class PCBridgeApplicationTest {
    @Test
    fun `startup failure is reported returned to caller and rolls back completed phases`() = runTest {
        val f = fixtures()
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
        verify(f.statsCollector).shutdown()
        verify(f.reliableEventOutbox).stop()
        verify(f.discordBridgeLifecycle).onShutdown(ShutdownReason.SERVER_STOP)
        verify(f.integrationRegistrar).disable()
        verify(f.featureRegistrar).unregister()
        verify(f.store).persist()
    }

    @Test
    fun `shutdown is phased and idempotent`() = runTest {
        val f = fixtures()
        f.application.start()
        f.application.stop()
        f.application.stop()

        assertEquals(ApplicationState.STOPPED, f.application.state)
        val order: InOrder =
            inOrder(
                f.voteServer,
                f.httpServer,
                f.reliableEventOutbox,
                f.statsCollector,
                f.integrationRegistrar,
                f.featureRegistrar,
                f.store,
            )
        order.verify(f.voteServer).stop()
        order.verify(f.httpServer).stop()
        order.verify(f.reliableEventOutbox).stop()
        order.verify(f.statsCollector).shutdown()
        order.verify(f.integrationRegistrar).disable()
        order.verify(f.featureRegistrar).unregister()
        order.verify(f.statsCollector).flush()
        order.verify(f.store).persist()
        verify(f.httpServer).stop()
        verify(f.httpServer).acceptIngress()
        verify(f.store).persist()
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
    fun `registrations and integrations resolve only after config and store hydration`() = runTest {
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

        val order: InOrder = inOrder(
            f.remoteConfig,
            f.store,
            f.featureRegistrar,
            f.integrationRegistrar,
            f.discordBridgeLifecycle,
            f.statsCollector,
            f.onlinePlayersReporter,
            f.httpServer,
            f.voteServer,
        )
        order.verify(f.remoteConfig).initialize()
        order.verify(f.store).hydrate()
        order.verify(f.featureRegistrar).register(emptyList())
        order.verify(f.integrationRegistrar).enable(emptyList())
        order.verify(f.discordBridgeLifecycle).start(announce = true)
        order.verify(f.statsCollector).start()
        order.verify(f.onlinePlayersReporter).start()
        order.verify(f.httpServer).start()
        order.verify(f.voteServer).start()
        order.verify(f.httpServer).acceptIngress()
    }

    @Test
    fun `start without handover resumes no sessions and announces the start`() = runTest {
        val f = fixtures()

        f.application.start()

        val order = inOrder(f.integrationRegistrar, f.sessionHandover, f.discordBridgeLifecycle)
        order.verify(f.integrationRegistrar).enable(any())
        order.verify(f.sessionHandover).resume(null)
        order.verify(f.discordBridgeLifecycle).start(announce = true)
    }

    @Test
    fun `start with handover resumes sessions after integrations and does not announce`() = runTest {
        val f = fixtures()

        f.application.start(ApplicationHandover(sessions = "exported"))

        val order = inOrder(f.featureRegistrar, f.integrationRegistrar, f.sessionHandover, f.discordBridgeLifecycle)
        order.verify(f.featureRegistrar).register(any())
        order.verify(f.integrationRegistrar).enable(any())
        order.verify(f.sessionHandover).resume("exported")
        order.verify(f.discordBridgeLifecycle).start(announce = false)
    }

    @Test
    fun `stop gives the shutdown reason to each shutdown action`() = runTest {
        val action = mock<ShutdownAction>()
        val f = fixtures(shutdownActions = { listOf(action) })
        f.application.start()

        f.application.stop(ShutdownReason.ENGINE_SWAP)

        verify(action).onShutdown(ShutdownReason.ENGINE_SWAP)
        verify(action, never()).onShutdown(ShutdownReason.SERVER_STOP)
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
    fun `swap exports states before the shutdown actions run`() = runTest {
        val events = mutableListOf<String>()
        val action = ShutdownAction { events.add("shutdown") }
        val f = fixtures(
            shutdownActions = { listOf(action) },
            stateHandovers = { listOf(FakeStateHandover("feature.v1", events)) },
        )
        f.application.start()

        f.application.stop(ShutdownReason.ENGINE_SWAP)

        assertEquals(listOf("export", "shutdown"), events)
        assertEquals(mapOf("feature.v1" to "exported"), f.application.exportedStates)
    }

    @Test
    fun `server stop does not export states`() = runTest {
        val events = mutableListOf<String>()
        val f = fixtures(stateHandovers = { listOf(FakeStateHandover("feature.v1", events)) })
        f.application.start()

        f.application.stop(ShutdownReason.SERVER_STOP)

        assertEquals(emptyList<String>(), events)
        assertEquals(emptyMap<String, String>(), f.application.exportedStates)
    }

    private class FakeStateHandover(
        override val handoverKey: String,
        private val events: MutableList<String>,
    ) : EngineStateHandover {
        override fun exportState(): String {
            events.add("export")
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
        verify(f.statsCollector).flush()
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
        verify(f.store, org.mockito.Mockito.never()).persist()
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
    fun `background service startup failure disables activated integrations`() = runTest {
        val failure = IllegalStateException("stats startup failed")
        val f = fixtures()
        doThrow(failure).whenever(f.statsCollector).start()

        val thrown = try {
            f.application.start()
            null
        } catch (caught: Throwable) {
            caught
        }

        assertSame(failure, thrown)
        verify(f.integrationRegistrar).disable()
        verify(f.featureRegistrar).unregister()
        verify(f.store).persist()
        verify(f.httpServer, never()).start()
    }

    private fun fixtures(
        featureRegistrations: () -> List<PaperFeatureRegistration> = { emptyList() },
        integrations: () -> List<PaperIntegration> = { emptyList() },
        shutdownActions: (() -> List<ShutdownAction>)? = null,
        stateHandovers: () -> List<EngineStateHandover> = { emptyList() },
    ): Fixtures {
        val errorTracker = mock<ErrorTracker>()
        val sentryProvider = mock<SentryProvider>()
        val remoteConfig = mock<RemoteConfig>()
        val store = mock<Store>()
        val featureRegistrar = mock<PaperFeatureRegistrar>()
        val integrationRegistrar = mock<PaperIntegrationRegistrar>()
        val discordBridgeLifecycle = mock<DiscordBridgeLifecycle>()
        val statsCollector = mock<StatsCollector>()
        val onlinePlayersReporter = mock<OnlinePlayersReporter>()
        val reliableEventOutbox = mock<ReliableEventOutbox>()
        val discordSend = mock<DiscordSend>()
        val httpServer = mock<HttpServer>()
        val voteServer = mock<VoteServer>()
        val timer = mock<SpigotTimer>()
        val sessionHandover = mock<SessionHandover>()
        val application = PCBridgeApplication(
            errorTracker = errorTracker,
            sentryProvider = sentryProvider,
            remoteConfig = remoteConfig,
            store = store,
            shutdownActions = shutdownActions ?: { listOf(discordBridgeLifecycle) },
            featureRegistrar = featureRegistrar,
            featureRegistrations = featureRegistrations,
            integrationRegistrar = integrationRegistrar,
            integrations = integrations,
            discordBridgeLifecycle = discordBridgeLifecycle,
            sessionHandover = sessionHandover,
            statsCollector = statsCollector,
            onlinePlayersReporter = onlinePlayersReporter,
            reliableEventOutbox = reliableEventOutbox,
            closePersistenceStore = {},
            discordSend = discordSend,
            httpServer = httpServer,
            voteServer = voteServer,
            timer = timer,
            stateHandovers = stateHandovers,
        )
        return Fixtures(
            application,
            errorTracker,
            sentryProvider,
            remoteConfig,
            store,
            featureRegistrar,
            integrationRegistrar,
            discordBridgeLifecycle,
            statsCollector,
            onlinePlayersReporter,
            reliableEventOutbox,
            httpServer,
            voteServer,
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
        val discordBridgeLifecycle: DiscordBridgeLifecycle,
        val statsCollector: StatsCollector,
        val onlinePlayersReporter: OnlinePlayersReporter,
        val reliableEventOutbox: ReliableEventOutbox,
        val httpServer: HttpServer,
        val voteServer: VoteServer,
        val timer: SpigotTimer,
        val sessionHandover: SessionHandover,
    )
}
