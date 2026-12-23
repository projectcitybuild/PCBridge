package com.projectcitybuild.pcbridge.app.engineapi

import org.bukkit.plugin.java.JavaPlugin

/**
 * What the loader gives to an engine.
 */
interface EngineHost {
    /**
     * The plugin that Paper loaded. Register listeners, tasks and coroutines
     * with this plugin. The loader removes them when it unloads the engine.
     */
    val plugin: JavaPlugin

    val retainedResources: RetainedResources

    /**
     * True if the loader starts an engine again because a newer engine did not
     * start. No engine is active while [EngineEntrypoint.prepare] runs then,
     * thus do not wait for the network in that function.
     */
    val isRollback: Boolean
}
