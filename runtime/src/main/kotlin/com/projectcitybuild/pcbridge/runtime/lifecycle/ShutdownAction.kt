package com.projectcitybuild.pcbridge.runtime.lifecycle

/**
 * Shutdown work contributed by runtime and feature Koin modules.
 *
 * Bind implementations to this interface so the application runs them before unregistering listeners.
 * Actions run in no specified order. For work that also starts, use [BackgroundService].
 */
fun interface ShutdownAction {
    suspend fun onShutdown(reason: ShutdownReason)
}
