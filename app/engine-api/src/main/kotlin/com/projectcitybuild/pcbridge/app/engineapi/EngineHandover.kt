package com.projectcitybuild.pcbridge.app.engineapi

/**
 * Data that an engine gives to the next engine in a swap.
 *
 * The values are text, because a class of the old engine must not go to the
 * new engine. Put a version in each key or value, because the next engine
 * can be a different version.
 */
class EngineHandover(
    val values: Map<String, String>,
) {
    companion object {
        /**
         * The handover of a swap in which the old engine gave no data.
         */
        val EMPTY = EngineHandover(emptyMap())
    }
}
