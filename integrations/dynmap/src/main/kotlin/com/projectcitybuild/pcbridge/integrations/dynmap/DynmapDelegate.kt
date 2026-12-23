package com.projectcitybuild.pcbridge.integrations.dynmap

import org.dynmap.DynmapCommonAPI
import org.dynmap.DynmapCommonAPIListener

class DynmapDelegate : DynmapCommonAPIListener() {
    private var dynmap: DynmapCommonAPI? = null

    val instance: DynmapCommonAPI?
        get() = dynmap

    init {
        register(this)
    }

    override fun apiEnabled(p0: DynmapCommonAPI?) {
        dynmap = p0
    }

    override fun apiDisabled(api: DynmapCommonAPI?) {
        dynmap = null
    }

    /**
     * Removes this listener from Dynmap. Dynmap keeps its listeners in a static
     * list, thus without this call the engine stays in memory after a hot reload.
     */
    fun close() {
        unregister(this)
        dynmap = null
    }
}
