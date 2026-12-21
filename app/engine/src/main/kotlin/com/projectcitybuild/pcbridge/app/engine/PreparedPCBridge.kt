package com.projectcitybuild.pcbridge.app.engine

import com.projectcitybuild.pcbridge.app.engineapi.EngineCommand
import com.projectcitybuild.pcbridge.app.engineapi.EngineHandover
import com.projectcitybuild.pcbridge.app.engineapi.PreparedEngine
import com.projectcitybuild.pcbridge.app.engineapi.StopReason
import com.projectcitybuild.pcbridge.core.observability.tracing.OpenTelemetryProvider
import com.projectcitybuild.pcbridge.core.observability.tracing.TracerFactory
import com.projectcitybuild.pcbridge.runtime.features.PaperFeatureRegistrar
import com.projectcitybuild.pcbridge.runtime.features.PaperFeatureRegistration
import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownReason
import com.projectcitybuild.pcbridge.runtime.remoteconfig.RemoteConfig
import com.projectcitybuild.pcbridge.runtime.state.handover.SessionHandover
import org.bukkit.plugin.java.JavaPlugin
import org.koin.core.KoinApplication
import org.koin.core.context.GlobalContext.startKoin
import org.koin.core.context.GlobalContext.stopKoin

/**
 * The PCBridge services of one engine, from build to shutdown.
 */
internal class PreparedPCBridge private constructor(
    private val container: KoinApplication,
    private val openTelemetryProvider: OpenTelemetryProvider,
    private val sessionHandover: SessionHandover,
    override val commands: List<EngineCommand>,
) : PreparedEngine {
    private var application: PCBridgeApplication? = null

    /**
     * The application that stopped last. It keeps its exported state for
     * [handover].
     */
    private var stoppedApplication: PCBridgeApplication? = null
    private val lifecycleTracer = TracerFactory.make("app.plugin.lifecycle")

    override suspend fun start(handover: EngineHandover?) {
        lifecycleTracer.trace("plugin.enable") {
            val startedApplication = createPCBridgeApplication(container.koin)
            application = startedApplication
            startedApplication.start(
                handover?.let { engineHandover ->
                    ApplicationHandover(
                        sessions = engineHandover.values[SESSIONS_KEY],
                        states = engineHandover.values
                            .filterKeys { it.startsWith(STATE_KEY_PREFIX) }
                            .mapKeys { (key, _) -> key.removePrefix(STATE_KEY_PREFIX) },
                    )
                },
            )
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
     * Exports the player sessions. The session store keeps its state after the
     * container closes, thus this works after [stop].
     */
    override fun handover() = EngineHandover(
        values = buildMap {
            put(SESSIONS_KEY, sessionHandover.export())
            stoppedApplication?.exportedStates?.forEach { (key, value) ->
                put(STATE_KEY_PREFIX + key, value)
            }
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

        suspend fun create(
            plugin: JavaPlugin,
            openTelemetryProvider: OpenTelemetryProvider,
        ): PreparedPCBridge {
            val container = startKoin { modules(pluginModules(plugin, openTelemetryProvider)) }
            return try {
                val koin = container.koin

                // Feature registrations make their hooks when Koin resolves
                // them, and some hooks read the remote configuration. This call
                // does not broadcast an event, and PCBridgeApplication.start()
                // uses the same snapshot.
                koin.get<RemoteConfig>().initialize()

                val commands = koin
                    .get<PaperFeatureRegistrar>()
                    .rootCommands(koin.getAll<PaperFeatureRegistration>())
                    .map { EngineCommand(node = it.literal(), description = it.description) }

                PreparedPCBridge(
                    container = container,
                    openTelemetryProvider = openTelemetryProvider,
                    sessionHandover = koin.get(),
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
