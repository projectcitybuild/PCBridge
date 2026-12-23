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
}
