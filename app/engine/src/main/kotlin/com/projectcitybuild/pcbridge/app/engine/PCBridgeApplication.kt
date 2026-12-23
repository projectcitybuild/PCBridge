package com.projectcitybuild.pcbridge.app.engine

import com.projectcitybuild.pcbridge.core.observability.errors.ErrorTracker
import com.projectcitybuild.pcbridge.core.observability.errors.SentryProvider
import com.projectcitybuild.pcbridge.core.observability.logging.logSync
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
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

enum class ApplicationState {
    NEW,
    STARTING,
    RUNNING,
    STOPPING,
    STOPPED,
    FAILED,
}

/**
 * The data that the previous engine gave in a swap.
 *
 * @param sessions The exported player sessions, or null if there are none.
 * @param states The state of each [EngineStateHandover], by its key.
 */
data class ApplicationHandover(
    val sessions: String?,
    val states: Map<String, String> = emptyMap(),
)

class PCBridgeApplication(
    private val errorTracker: ErrorTracker,
    private val sentryProvider: SentryProvider,
    private val remoteConfig: RemoteConfig,
    private val store: Store,
    private val shutdownActions: () -> List<ShutdownAction>,
    private val featureRegistrar: PaperFeatureRegistrar,
    private val featureRegistrations: () -> List<PaperFeatureRegistration>,
    private val integrationRegistrar: PaperIntegrationRegistrar,
    private val integrations: () -> List<PaperIntegration>,
    backgroundServices: List<BackgroundService>,
    private val sessionHandover: SessionHandover,
    private val reliableEventOutbox: ReliableEventOutbox,
    private val openPersistenceStore: suspend () -> Unit,
    private val closePersistenceStore: () -> Unit,
    private val discordSend: DiscordSend,
    private val httpServer: HttpServer,
    private val timer: SpigotTimer,
    private val stateHandovers: () -> List<EngineStateHandover> = { emptyList() },
    private val awaitWorkInProgress: suspend (timeout: Duration) -> Unit = {},
    private val timeSource: TimeSource = TimeSource.Monotonic,
) {
    private val lifecycleMutex = Mutex()
    private val backgroundServices = backgroundServices.sortedBy { it.priority }

    private companion object {
        val stopBudget = 20.seconds
        val cleanupStepTimeout = 6.seconds
        val workInProgressTimeout = 2.seconds
        val minimumStopStepTimeout = 500.milliseconds
    }

    @Volatile
    var state: ApplicationState = ApplicationState.NEW
        private set

    private var storeHydrated = false
    private var featureRegistrationAttempted = false
    private var integrationsEnabled = false
    private var httpServerStartAttempted = false
    private var sentryInitialized = false
    private var resolvedStateHandovers: List<EngineStateHandover> = emptyList()

    /**
     * True when the session store has the sessions of the previous engine. From
     * then, this engine changes and ends sessions.
     */
    @Volatile
    private var sessionsRestored = false

    /**
     * The state that this engine exported when it stopped for a swap, or null if
     * it did not run.
     */
    @Volatile
    private var exportedStates: Map<String, String>? = null

    /**
     * Gets the data for the next engine. Call this after [stop].
     *
     * If this engine did not start, a part of the data can be the data of the
     * previous engine. The sessions come from this engine as soon as it restored
     * them. Without this, the next engine ends the sessions again that this
     * engine ended.
     *
     * @param received The data that this engine got from the previous engine.
     */
    fun handover(received: ApplicationHandover?) = ApplicationHandover(
        sessions = if (sessionsRestored) sessionHandover.export() else received?.sessions,
        states = exportedStates ?: received?.states.orEmpty(),
    )

    /**
     * @param handover The data from the previous engine in a swap, or null when
     * the server starts.
     */
    suspend fun start(handover: ApplicationHandover? = null) = lifecycleMutex.withLock {
        check(state == ApplicationState.NEW) { "Cannot start application in state $state" }
        state = ApplicationState.STARTING
        try {
            startRuntime(handover)
        } catch (failure: Throwable) {
            if (failure !is CancellationException) {
                errorTracker.reportSafely(failure)
            }
            state = ApplicationState.FAILED
            rollback(failure, handover)
            throw failure
        }
    }

    suspend fun stop(reason: ShutdownReason = ShutdownReason.SERVER_STOP) {
        // Complete shutdown before propagating cancellation from the caller.
        val cleanupFailure: Throwable? = try {
            withContext(NonCancellable) {
                lifecycleMutex.withLock { stopWithLockHeld(reason) }
            }
            null
        } catch (failure: Throwable) {
            failure
        }

        try {
            currentCoroutineContext().ensureActive()
        } catch (cancellation: CancellationException) {
            cleanupFailure?.let(cancellation::addSuppressed)
            throw cancellation
        }
        cleanupFailure?.let { throw it }
    }

    private suspend fun startRuntime(handover: ApplicationHandover?) {
        sentryInitialized = true
        sentryProvider.init()

        remoteConfig.initialize()
        store.hydrate()
        storeHydrated = true
        // The previous engine uses the database until it stops, thus do not
        // open the database when Koin makes the services.
        openPersistenceStore()
        reliableEventOutbox.start()

        // Restore the state before the listeners become active, thus the
        // listeners see the state of the previous engine.
        resolvedStateHandovers = stateHandovers()
        restoreStates(handover?.states.orEmpty())
        sessionHandover.restore(handover?.sessions)
        sessionsRestored = true

        featureRegistrationAttempted = true // Registration can fail after partial setup.
        featureRegistrar.register(featureRegistrations())

        integrationRegistrar.enable(integrations())
        integrationsEnabled = true

        // The listeners and integrations are active now, thus they receive the
        // state events of the players who are online.
        sessionHandover.resume()

        val startReason = if (handover == null) StartReason.SERVER_START else StartReason.ENGINE_SWAP
        startServices(StartStage.BEFORE_HTTP_SERVER, startReason)
        httpServerStartAttempted = true // The server can be active if the start is cancelled.
        httpServer.start()
        startServices(StartStage.AFTER_HTTP_SERVER, startReason)
        state = ApplicationState.RUNNING
        httpServer.acceptIngress()
    }

    private suspend fun startServices(
        stage: StartStage,
        reason: StartReason,
    ) = backgroundServices
        .filter { it.stage == stage }
        .forEach { it.start(reason) }

    private suspend fun stopWithLockHeld(reason: ShutdownReason) {
        if (state == ApplicationState.STOPPED) return

        if (reason == ShutdownReason.ENGINE_SWAP && state == ApplicationState.RUNNING) {
            // The services are necessary for this work, and the work can change
            // the state. Do not do this when the server stops: work that needs
            // the server thread cannot complete then.
            awaitWorkInProgress(workInProgressTimeout)
            // Export before the shutdown, because the shutdown cancels the work
            // that holds some of the state.
            exportedStates = exportStates(afterShutdown = false)
        }
        state = ApplicationState.STOPPING
        try {
            val failures = cleanUp(reason)
            exportedStates = exportedStates?.plus(exportStates(afterShutdown = true))
            throwCleanupFailures(failures)
        } finally {
            state = ApplicationState.STOPPED
        }
    }

    private suspend fun rollback(
        originalFailure: Throwable,
        originalHandover: ApplicationHandover?,
    ) = withContext(NonCancellable) {
        // A failed start does not end player sessions: the loader gives the
        // sessions to the engine that it starts next.
        val reason = if (originalHandover == null) ShutdownReason.SERVER_STOP else ShutdownReason.ENGINE_SWAP
        cleanUp(reason).forEach(originalFailure::addSuppressed)
        state = ApplicationState.FAILED
    }

    private suspend fun restoreStates(states: Map<String, String>) {
        val known = resolvedStateHandovers.map { it.handoverKey }.toSet()
        states.keys.filter { it !in known }.forEach { key ->
            logSync.warn { "No feature can read the state \"$key\" of the previous engine. The state is not restored." }
        }
        resolvedStateHandovers.forEach { handover ->
            val value = states[handover.handoverKey] ?: return@forEach
            try {
                handover.restoreState(value)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: Exception) {
                // The feature starts empty. This must not stop the engine.
                logSync.error(failure) { "Could not restore the state \"${handover.handoverKey}\"" }
                errorTracker.reportSafely(failure)
            }
        }
    }

    private fun exportStates(afterShutdown: Boolean): Map<String, String> = buildMap {
        resolvedStateHandovers.filter { it.exportsAfterShutdown == afterShutdown }.forEach { handover ->
            try {
                handover.exportState()?.let { put(handover.handoverKey, it) }
            } catch (failure: Exception) {
                logSync.error(failure) { "Could not export the state \"${handover.handoverKey}\"" }
                errorTracker.reportSafely(failure)
            }
        }
    }

    /**
     * Runs all cleanup steps, also if a step fails or does not complete in time.
     *
     * The steps that use the network share [stopBudget], because they can be
     * slow. The steps that save the state and release the resources of the
     * server do not use that budget: the next engine needs them in a hot reload.
     */
    private suspend fun cleanUp(reason: ShutdownReason): List<Throwable> {
        val failures = mutableListOf<Throwable>()
        val budget = StopBudget(timeSource.markNow() + stopBudget)

        runShutdownActions(failures, budget, reason)
        stopServices(StartStage.AFTER_HTTP_SERVER, failures, budget, reason)
        stopHttpServer(failures, budget)
        stopOutbox(failures, budget)
        stopServices(StartStage.BEFORE_HTTP_SERVER, failures, budget, reason)
        stopSharedServices(failures, budget)

        disableIntegrations(failures)
        unregisterFeatures(failures)
        persistState(failures)
        closePersistenceStore(failures)
        reportCleanupFailures(failures)
        closeSentry(failures)
        return failures
    }

    private class StopBudget(
        private val end: TimeMark,
    ) {
        /**
         * The time for the next step. When there is no budget left, a step gets
         * a short time, because it must at least start to stop its service.
         */
        fun nextTimeout(): Duration = (-end.elapsedNow()).coerceIn(minimumStopStepTimeout, cleanupStepTimeout)
    }

    private suspend fun stopHttpServer(
        failures: MutableList<Throwable>,
        budget: StopBudget,
    ) {
        if (!httpServerStartAttempted) return

        attemptCleanupStep(failures, budget.nextTimeout()) {
            httpServer.stop()
            httpServerStartAttempted = false
        }
    }

    private suspend fun runShutdownActions(
        failures: MutableList<Throwable>,
        budget: StopBudget,
        reason: ShutdownReason,
    ) {
        val actions = try {
            shutdownActions()
        } catch (failure: Throwable) {
            failures.add(failure)
            return
        }

        actions.forEach { action ->
            attemptCleanupStep(failures, budget.nextTimeout()) { action.onShutdown(reason) }
        }
    }

    private suspend fun stopServices(
        stage: StartStage,
        failures: MutableList<Throwable>,
        budget: StopBudget,
        reason: ShutdownReason,
    ) = backgroundServices
        .filter { it.stage == stage }
        .asReversed()
        .forEach { service -> attemptCleanupStep(failures, budget.nextTimeout()) { service.stop(reason) } }

    /**
     * Stops the services that background services and features use together.
     */
    private suspend fun stopSharedServices(
        failures: MutableList<Throwable>,
        budget: StopBudget,
    ) {
        attemptCleanupStep(failures, budget.nextTimeout()) { discordSend.shutdown() }
        attemptCleanupStep(failures, budget.nextTimeout()) { timer.shutdownAndJoin() }
    }

    private suspend fun stopOutbox(
        failures: MutableList<Throwable>,
        budget: StopBudget,
    ) {
        attemptCleanupStep(failures, budget.nextTimeout()) { reliableEventOutbox.stop() }
    }

    private suspend fun closePersistenceStore(failures: MutableList<Throwable>) {
        attemptCleanupStep(failures) { closePersistenceStore.invoke() }
    }

    private suspend fun disableIntegrations(failures: MutableList<Throwable>) {
        if (!integrationsEnabled) return

        attemptCleanupStep(failures) {
            integrationRegistrar.disable()
            integrationsEnabled = false
        }
    }

    private suspend fun unregisterFeatures(failures: MutableList<Throwable>) {
        if (!featureRegistrationAttempted) return

        attemptCleanupStep(failures) {
            featureRegistrar.unregister()
            featureRegistrationAttempted = false
        }
    }

    private suspend fun persistState(failures: MutableList<Throwable>) {
        backgroundServices.forEach { service ->
            attemptCleanupStep(failures) { service.onListenersStopped() }
        }
        if (!storeHydrated) return

        attemptCleanupStep(failures) {
            store.persist()
            storeHydrated = false
        }
        attemptCleanupStep(failures) { store.close() }
    }

    private fun reportCleanupFailures(failures: List<Throwable>) {
        failures.forEach(errorTracker::reportSafely)
    }

    private suspend fun closeSentry(failures: MutableList<Throwable>) {
        if (sentryInitialized) {
            attemptCleanupStep(failures) {
                sentryProvider.close()
                sentryInitialized = false
            }
        }
    }

    private suspend fun attemptCleanupStep(
        failures: MutableList<Throwable>,
        timeout: Duration = cleanupStepTimeout,
        action: suspend () -> Unit,
    ) {
        try {
            withTimeout(timeout) { action() }
        } catch (failure: Throwable) {
            failures.add(failure)
        }
    }

    private fun throwCleanupFailures(failures: List<Throwable>) {
        val first = failures.firstOrNull() ?: return
        failures.drop(1).forEach(first::addSuppressed)
        throw first
    }
}
