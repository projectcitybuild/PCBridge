package com.projectcitybuild.pcbridge.runtime.lifecycle

/**
 * Shutdown work contributed by runtime and feature Koin modules.
 *
 * Bind implementations to this interface so the application runs them before unregistering listeners.
 */
fun interface ShutdownAction {
    suspend fun onShutdown(reason: ShutdownReason)
}
