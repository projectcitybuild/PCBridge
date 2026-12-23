package com.projectcitybuild.pcbridge.app.engineapi

/**
 * An engine that is built, but not started.
 */
interface PreparedEngine {
    /**
     * The root commands of the engine.
     *
     * The loader does not register these nodes with Paper. It registers a copy
     * that sends each call to the engine that is active. Thus the command tree
     * must not change between two engines that the loader swaps without a
     * restart.
     */
    val commands: List<EngineCommand>

    /**
     * Starts the services of the engine.
     *
     * If this function fails, the loader calls [stop].
     *
     * @param handover The data that the previous engine gave in a swap, or
     * null when the server starts.
     */
    suspend fun start(handover: EngineHandover?)

    /**
     * Stops the services of the engine and releases its resources.
     */
    suspend fun stop(reason: StopReason)

    /**
     * Gets the data for the next engine. The loader calls this function after
     * [stop] with [StopReason.SWAP], also if [start] or [stop] failed.
     *
     * An engine that did not start must also give the data that it received and
     * did not use, because the loader starts a different engine next.
     */
    fun handover(): EngineHandover

    /**
     * Releases the resources of an engine that did not start.
     */
    fun discard()
}
