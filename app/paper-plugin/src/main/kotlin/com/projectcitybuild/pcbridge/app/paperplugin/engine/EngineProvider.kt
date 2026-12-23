package com.projectcitybuild.pcbridge.app.paperplugin.engine

/**
 * Finds, loads and prepares engines.
 */
interface EngineProvider {
    /**
     * Removes files that an earlier server run left.
     */
    fun cleanUp()

    /**
     * Loads and prepares the newest engine JAR.
     */
    suspend fun loadNewest(): LoadedEngine

    /**
     * Loads and prepares the JAR of [engine] again, in a new class loader.
     */
    suspend fun reload(engine: LoadedEngine): LoadedEngine

    /**
     * Gets the labels of the engines that are unloaded, but that are still in
     * memory. An engine can stay in this list until the next garbage collection.
     */
    fun unloadedEnginesInMemory(): List<String>
}
