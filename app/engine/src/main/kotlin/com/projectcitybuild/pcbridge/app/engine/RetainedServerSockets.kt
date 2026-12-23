package com.projectcitybuild.pcbridge.app.engine

import com.projectcitybuild.pcbridge.app.engineapi.RetainedResources
import com.projectcitybuild.pcbridge.runtime.lifecycle.ServerSocketHandover
import java.net.ServerSocket

/**
 * Gives server sockets to the next engine through the loader.
 */
internal class RetainedServerSockets(
    private val resources: RetainedResources,
) : ServerSocketHandover {
    override fun give(
        key: String,
        socket: ServerSocket,
    ) = resources.retain(key, socket)

    override fun take(key: String): ServerSocket? = resources.take(key) as? ServerSocket
}
