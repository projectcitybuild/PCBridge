package com.projectcitybuild.pcbridge.runtime.lifecycle

/**
 * Work of a feature that runs while the engine runs, for example a server or a
 * repeating job. Bind implementations to this interface in the Koin module of
 * the feature.
 *
 * Services start in the order of their [stage] and [priority], after the
 * listeners and integrations are active. They stop in the opposite order. If a
 * service cannot start, the engine does not start.
 *
 * For work that only occurs at shutdown, use [ShutdownAction].
 */
interface BackgroundService {
    /**
     * In a stage, services with a lower priority start first and stop last.
     */
    val priority: Int

    val stage: StartStage
        get() = StartStage.CORE

    suspend fun start(reason: StartReason)

    /**
     * Stops the service. The engine also calls this if [start] failed, or if
     * the engine failed before it called [start]. Thus this function must be
     * safe in these conditions.
     */
    suspend fun stop(reason: ShutdownReason)

    /**
     * The listeners continue to receive events after [stop]. Use this function
     * to save the data that they changed. The database is open, but the outbox
     * does not send events.
     */
    suspend fun onListenersStopped() = Unit
}

enum class StartStage {
    CORE,

    /**
     * For a service that receives work from outside, for example votes. It
     * starts when all other services are ready. It stops before the outbox,
     * which keeps that work.
     */
    EXTERNAL_INPUT,
}

enum class StartReason {
    /**
     * The server starts, or Paper enables the plugin.
     */
    SERVER_START,

    /**
     * The loader replaces the engine. Players stay connected. Do not announce
     * that the server starts.
     */
    ENGINE_SWAP,
}
