package com.projectcitybuild.pcbridge.runtime.lifecycle

enum class ShutdownReason {
    /**
     * The server stops, or Paper disables the plugin. Players disconnect.
     */
    SERVER_STOP,

    /**
     * The loader replaces the engine. Players stay connected, and the next
     * engine continues their sessions. Do not end sessions or announce that
     * the server stops.
     */
    ENGINE_SWAP,
}
