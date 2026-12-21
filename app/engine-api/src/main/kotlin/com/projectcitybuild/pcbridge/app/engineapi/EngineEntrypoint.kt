package com.projectcitybuild.pcbridge.app.engineapi

/**
 * The entry point of an engine JAR.
 *
 * The loader finds the implementation with [java.util.ServiceLoader]. Thus the
 * engine JAR must list it in `META-INF/services`.
 */
interface EngineEntrypoint {
    /**
     * The [EngineApi.VERSION] that the engine was compiled with.
     *
     * Do not change the signature of this property. The loader reads it before
     * it uses other members of this interface.
     */
    val apiVersion: Int

    /**
     * Builds the engine and its command tree.
     *
     * The old engine can still run while this function runs. Thus do not start
     * services, register listeners or change server state in this function: the
     * loader can discard the result if the command tree is not compatible. You
     * can read configuration that the command tree needs.
     */
    suspend fun prepare(host: EngineHost): PreparedEngine
}
