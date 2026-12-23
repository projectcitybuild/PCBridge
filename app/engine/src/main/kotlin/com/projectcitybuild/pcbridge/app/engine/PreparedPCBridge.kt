package com.projectcitybuild.pcbridge.app.engine

import com.projectcitybuild.pcbridge.app.engineapi.EngineCommand
import com.projectcitybuild.pcbridge.app.engineapi.EngineHandover
import com.projectcitybuild.pcbridge.app.engineapi.PreparedEngine
import com.projectcitybuild.pcbridge.app.engineapi.StopReason
import com.projectcitybuild.pcbridge.core.observability.tracing.OpenTelemetryProvider
import com.projectcitybuild.pcbridge.core.observability.tracing.TracerFactory
import com.projectcitybuild.pcbridge.runtime.features.PaperFeatureRegistrar
import com.projectcitybuild.pcbridge.runtime.features.PaperFeatureRegistration
import com.projectcitybuild.pcbridge.runtime.lifecycle.ServerSocketHandover
import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownReason
import com.projectcitybuild.pcbridge.runtime.remoteconfig.RemoteConfig
import org.bukkit.plugin.java.JavaPlugin
import org.koin.core.KoinApplication
import org.koin.core.context.GlobalContext.startKoin
import org.koin.core.context.GlobalContext.stopKoin
import org.koin.dsl.module

/**
 * The PCBridge services of one engine, from build to shutdown.
 */
internal class PreparedPCBridge private constructor(
    private val container: KoinApplication,
    private val openTelemetryProvider: OpenTelemetryProvider,
    override val commands: List<EngineCommand>,
) : PreparedEngine {
    private var application: PCBridgeApplication? = null

    /**
     * The application that stopped last. It keeps its exported state for
     * [handover].
     */
    private var stoppedApplication: PCBridgeApplication? = null
    private var receivedHandover: ApplicationHandover? = null
    private val lifecycleTracer = TracerFactory.make("app.plugin.lifecycle")

    override suspend fun start(handover: EngineHandover?) {
        receivedHandover = handover?.toApplicationHandover()
        lifecycleTracer.trace("plugin.enable") {
            val startedApplication = createPCBridgeApplication(container.koin)
            application = startedApplication
            startedApplication.start(receivedHandover)
        }
    }

    override suspend fun stop(reason: StopReason) {
        lifecycleTracer.trace("plugin.disable") {
            try {
                shutdownPluginRuntime(
                    application = application,
                    reason = when (reason) {
                        StopReason.SERVER_STOP -> ShutdownReason.SERVER_STOP
                        StopReason.SWAP -> ShutdownReason.ENGINE_SWAP
                    },
                    closeContainer = container::close,
                    ownsGlobalKoin = true,
                    stopGlobalKoin = ::stopKoin,
                )
            } finally {
                stoppedApplication = application
                application = null
                openTelemetryProvider.close()
            }
        }
    }

    /**
     * The session store keeps its state after the container closes, thus this
     * works after [stop].
     */
    override fun handover(): EngineHandover {
        val received = receivedHandover
        return (stoppedApplication?.handover(received) ?: received).toEngineHandover()
    }

    private fun EngineHandover.toApplicationHandover() = ApplicationHandover(
        sessions = values[SESSIONS_KEY],
        states = values
            .filterKeys { it.startsWith(STATE_KEY_PREFIX) }
            .mapKeys { (key, _) -> key.removePrefix(STATE_KEY_PREFIX) },
    )

    private fun ApplicationHandover?.toEngineHandover() = EngineHandover(
        values = buildMap {
            this@toEngineHandover?.sessions?.let { put(SESSIONS_KEY, it) }
            this@toEngineHandover?.states?.forEach { (key, value) -> put(STATE_KEY_PREFIX + key, value) }
        },
    )

    override fun discard() {
        try {
            container.close()
            stopKoin()
        } finally {
            openTelemetryProvider.close()
        }
    }

    companion object {
        private const val SESSIONS_KEY = "pcbridge.sessions"
        private const val STATE_KEY_PREFIX = "pcbridge.state."

        /**
         * @param preferSavedConfig Uses the last known remote configuration, and
         * does not wait for PCB.
         */
        suspend fun create(
            plugin: JavaPlugin,
            serverSocketHandover: ServerSocketHandover,
            openTelemetryProvider: OpenTelemetryProvider,
            preferSavedConfig: Boolean,
        ): PreparedPCBridge {
            val container = startKoin {
                modules(pluginModules(plugin, openTelemetryProvider) + module { single { serverSocketHandover } })
            }
            return try {
                val koin = container.koin

                // Feature registrations make their hooks when Koin resolves
                // them, and some hooks read the remote configuration. This call
                // does not broadcast an event, and PCBridgeApplication.start()
                // uses the same snapshot.
                koin.get<RemoteConfig>().initialize(preferSaved = preferSavedConfig)

                val commands = koin
                    .get<PaperFeatureRegistrar>()
                    .rootCommands(koin.getAll<PaperFeatureRegistration>())
                    .map { EngineCommand(node = it.literal(), description = it.description) }

                PreparedPCBridge(
                    container = container,
                    openTelemetryProvider = openTelemetryProvider,
                    commands = commands,
                )
            } catch (failure: Throwable) {
                try {
                    container.close()
                    stopKoin()
                } catch (closeFailure: Throwable) {
                    failure.addSuppressed(closeFailure)
                }
                throw failure
            }
        }
    }
}

internal suspend fun shutdownPluginRuntime(
    application: PCBridgeApplication?,
    reason: ShutdownReason = ShutdownReason.SERVER_STOP,
    closeContainer: () -> Unit,
    ownsGlobalKoin: Boolean,
    stopGlobalKoin: () -> Unit,
) {
    val failures = mutableListOf<Throwable>()
    attemptCleanup(failures) { application?.stop(reason) }
    attemptCleanup(failures, closeContainer)
    if (ownsGlobalKoin) {
        attemptCleanup(failures, stopGlobalKoin)
    }
    throwCleanupFailures(failures)
}

private suspend fun attemptCleanup(
    failures: MutableList<Throwable>,
    action: suspend () -> Unit,
) {
    try {
        action()
    } catch (failure: Throwable) {
        failures.add(failure)
    }
}

private fun throwCleanupFailures(failures: List<Throwable>) {
    val firstFailure = failures.firstOrNull() ?: return
    failures.drop(1).forEach(firstFailure::addSuppressed)
    throw firstFailure
}
