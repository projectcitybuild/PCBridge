package com.projectcitybuild.pcbridge.runtime.lifecycle

import java.net.ServerSocket

/**
 * Keeps a server socket open during a hot reload. The operating system lets
 * clients wait until the next engine accepts them, and does not refuse them.
 *
 * Use this for clients that do not try again.
 */
interface ServerSocketHandover {
    /**
     * Gives [socket] to the next engine. Call this when a service stops with
     * [ShutdownReason.ENGINE_SWAP].
     */
    fun give(
        key: String,
        socket: ServerSocket,
    )

    /**
     * Takes the socket of the previous engine, or null if there is none. The
     * caller must close it.
     */
    fun take(key: String): ServerSocket?
}
