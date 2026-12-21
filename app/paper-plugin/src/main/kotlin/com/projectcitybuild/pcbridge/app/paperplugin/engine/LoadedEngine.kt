package com.projectcitybuild.pcbridge.app.paperplugin.engine

import com.projectcitybuild.pcbridge.app.engineapi.PreparedEngine

/**
 * An engine that the loader loaded and prepared.
 */
interface LoadedEngine {
    val prepared: PreparedEngine

    /**
     * A short text that identifies the engine in messages, for example its
     * version and file name.
     */
    val label: String

    /**
     * Closes the class loader of the engine. Call this after the engine
     * stops, or after the loader discards it.
     */
    fun closeClassLoader()

    /**
     * Deletes the files that the loader made for this engine.
     */
    fun deleteFiles()
}
