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
     * Gets the labels of the unloaded engines that a garbage collection should
     * have removed from the memory, but did not. An engine that waits for a
     * garbage collection is not in this list.
     */
    fun leakedEngines(): List<String>
}
