package com.projectcitybuild.pcbridge.app.engineapi

/**
 * Resources that stay open while no engine is active in a swap. For example, a
 * server socket: the operating system then lets clients wait, and does not
 * refuse them.
 *
 * Use only classes of the JDK. A class of the old engine must not go to the new
 * engine.
 */
interface RetainedResources {
    /**
     * Gives an open resource to the next engine. Call this in
     * [PreparedEngine.stop] with [StopReason.SWAP]. The loader closes the
     * resource if the next engine does not take it.
     *
     * @param key Identifies the resource. Change it when a resource with the same
     * purpose is not compatible with older engines.
     */
    fun retain(
        key: String,
        resource: AutoCloseable,
    )

    /**
     * Takes a resource of the previous engine. The caller must close it.
     *
     * @return null if there is no resource.
     */
    fun take(key: String): AutoCloseable?
}
