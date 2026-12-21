package com.projectcitybuild.pcbridge.app.paperplugin.engine

import java.net.URLClassLoader
import java.nio.file.Path

/**
 * Loads the classes of one engine JAR.
 *
 * The class loader asks its parent first. Thus the engine uses the copies of the
 * Kotlin, coroutine and MCCoroutine libraries, and of the engine API, that the
 * loader JAR contains.
 */
class EngineClassLoader(
    jar: Path,
    parent: ClassLoader,
) : URLClassLoader("pcbridge-engine", arrayOf(jar.toUri().toURL()), parent)
