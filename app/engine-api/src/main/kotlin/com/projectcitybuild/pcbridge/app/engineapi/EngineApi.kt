package com.projectcitybuild.pcbridge.app.engineapi

object EngineApi {
    /**
     * The version of the contract between the loader and an engine.
     *
     * Increment this value when you make a change to this module that is not
     * compatible with an older loader or engine. The loader does not load an
     * engine that has a different value.
     */
    const val VERSION = 2
}
