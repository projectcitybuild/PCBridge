package com.projectcitybuild.pcbridge.app.paperplugin.engine

import java.io.IOException
import java.net.URLClassLoader
import java.nio.file.Path
import java.security.CodeSource
import java.security.ProtectionDomain
import java.security.cert.Certificate
import java.util.jar.JarFile
import java.util.jar.Manifest
import java.util.zip.ZipFile

/**
 * Loads the classes of one engine JAR.
 *
 * The class loader asks its parent first. Thus the engine uses the copies of the
 * Kotlin, coroutine and MCCoroutine libraries, and of the engine API, that the
 * loader JAR contains.
 *
 * This class loader defines the classes itself, because of memory. A new thread
 * keeps the protection domains of all classes that are on the stack at that
 * time. The protection domain of a usual [URLClassLoader] has a reference to the
 * class loader. Thus, if engine code causes a shared thread pool to make a
 * thread, for example the pool of the coroutines or of the server, that thread
 * keeps the engine in memory. The protection domain here has no such reference.
 */
class EngineClassLoader(
    jar: Path,
    parent: ClassLoader,
) : URLClassLoader("pcbridge-engine", arrayOf(jar.toUri().toURL()), parent) {
    private val location = jar.toUri().toURL()

    // Use the class versions for this Java version, if the JAR has more than one.
    private val jarFile = JarFile(jar.toFile(), true, ZipFile.OPEN_READ, Runtime.version())
    private val manifest by lazy { jarFile.manifest ?: Manifest() }
    private val protectionDomain = ProtectionDomain(
        CodeSource(location, null as Array<Certificate>?),
        null,
    )

    override fun findClass(name: String): Class<*> {
        val content = try {
            jarFile
                .getJarEntry(name.replace('.', '/') + ".class")
                ?.let { entry -> jarFile.getInputStream(entry).use { it.readBytes() } }
        } catch (failure: IOException) {
            throw ClassNotFoundException(name, failure)
        } catch (failure: IllegalStateException) {
            // The class loader is closed.
            throw ClassNotFoundException(name, failure)
        } ?: throw ClassNotFoundException(name)

        val packageName = name.substringBeforeLast('.', missingDelimiterValue = "")
        if (packageName.isNotEmpty() && getDefinedPackage(packageName) == null) {
            definePackage(packageName, manifest, location)
        }
        return defineClass(name, content, 0, content.size, protectionDomain)
    }

    override fun close() {
        try {
            super.close()
        } finally {
            jarFile.close()
        }
    }
}
