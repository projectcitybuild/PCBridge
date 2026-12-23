package com.projectcitybuild.pcbridge.runtime.lifecycle

/**
 * Shutdown work contributed by runtime and feature Koin modules.
 *
 * Bind implementations to this interface so the application runs them before unregistering listeners.
 */
fun interface ShutdownAction {
    /**
     * Actions with a lower priority run first. Actions with the same priority
     * run in no specified order.
     */
    val priority: Int get() = 0

    suspend fun onShutdown(reason: ShutdownReason)
}
