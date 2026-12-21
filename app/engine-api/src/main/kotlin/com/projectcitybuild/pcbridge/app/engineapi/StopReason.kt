package com.projectcitybuild.pcbridge.app.engineapi

enum class StopReason {
    /**
     * The server stops, or Paper disables the plugin. Players disconnect.
     */
    SERVER_STOP,

    /**
     * The loader replaces the engine. Players stay connected, and the next
     * engine continues their sessions.
     */
    SWAP,
}
