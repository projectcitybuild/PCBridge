package com.projectcitybuild.pcbridge.platform.paper.lifecycle

/**
 * State in memory that a feature gives to the next engine in a hot reload.
 *
 * Bind implementations to this interface. In a hot reload:
 *
 * 1. The old engine calls [exportState] when it starts to stop, before its
 *    shutdown actions run. If [exportsAfterShutdown] is true, the old engine
 *    calls it after all services stopped.
 * 2. The new engine calls [restoreState] after the configuration and the
 *    store are ready, before its listeners become active.
 *
 * The state goes from one engine to the next as text, because the classes of
 * the old engine must not go to the new engine.
 */
interface EngineStateHandover {
    /**
     * A unique key that includes a format version, for example
     * `teleportation.requests.v1`. Change the version when you make a change
     * that the previous format cannot read. The new engine then does not get
     * the old state, and the feature starts empty.
     */
    val handoverKey: String

    /**
     * True if the state is complete only when the services of the engine
     * stopped. For example, text that a service did not send.
     */
    val exportsAfterShutdown: Boolean
        get() = false

    /**
     * @return the state as text, or null if there is no state to give.
     */
    fun exportState(): String?

    suspend fun restoreState(state: String)
}
