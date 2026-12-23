package com.projectcitybuild.pcbridge.app.paperplugin.engine

import com.projectcitybuild.pcbridge.app.engineapi.RetainedResources
import java.util.concurrent.ConcurrentHashMap
import java.util.logging.Level
import java.util.logging.Logger

/**
 * Keeps the resources that an engine gives to the next engine.
 */
class RetainedResourceStore(
    private val logger: Logger,
) : RetainedResources {
    private val resources = ConcurrentHashMap<String, AutoCloseable>()

    override fun retain(
        key: String,
        resource: AutoCloseable,
    ) {
        resources.put(key, resource)?.let { close(key, it) }
    }

    override fun take(key: String): AutoCloseable? = resources.remove(key)

    /**
     * Closes the resources that no engine took.
     */
    fun closeAll() = resources.keys.toList().forEach { key ->
        resources.remove(key)?.let { close(key, it) }
    }

    private fun close(
        key: String,
        resource: AutoCloseable,
    ) {
        try {
            resource.close()
        } catch (failure: Exception) {
            logger.log(Level.WARNING, "Could not close the resource \"$key\" of an old engine", failure)
        }
    }
}
