package com.projectcitybuild.pcbridge.app.engine

import com.projectcitybuild.pcbridge.app.engineapi.EngineApi
import com.projectcitybuild.pcbridge.app.engineapi.EngineEntrypoint
import com.projectcitybuild.pcbridge.app.engineapi.EngineHost
import com.projectcitybuild.pcbridge.app.engineapi.PreparedEngine
import com.projectcitybuild.pcbridge.core.observability.logging.Logger
import com.projectcitybuild.pcbridge.core.observability.tracing.OpenTelemetryProvider
import com.projectcitybuild.pcbridge.core.observability.tracing.TracerFactory

/**
 * The entry point that the loader plugin finds in the engine JAR.
 */
class PCBridgeEngine : EngineEntrypoint {
    override val apiVersion: Int = EngineApi.VERSION

    override suspend fun prepare(host: EngineHost): PreparedEngine {
        // Each engine has its own class loader, thus its own copy of these
        // static values.
        Logger.configure(namespace = "com.projectcitybuild.pcbridge")
        val openTelemetryProvider = OpenTelemetryProvider()
        TracerFactory.configure(openTelemetryProvider)

        return try {
            PreparedPCBridge.create(
                plugin = host.plugin,
                serverSocketHandover = RetainedServerSockets(host.retainedResources),
                openTelemetryProvider = openTelemetryProvider,
                preferSavedConfig = host.isRollback,
            )
        } catch (failure: Throwable) {
            try {
                openTelemetryProvider.close()
            } catch (closeFailure: Throwable) {
                failure.addSuppressed(closeFailure)
            }
            throw failure
        }
    }
}
