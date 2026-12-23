package com.projectcitybuild.pcbridge.app.paperplugin.engine

import com.projectcitybuild.pcbridge.app.engineapi.EngineApi
import com.projectcitybuild.pcbridge.app.engineapi.EngineEntrypoint
import com.projectcitybuild.pcbridge.app.engineapi.EngineHost
import com.projectcitybuild.pcbridge.app.engineapi.PreparedEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.ServiceLoader
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.jar.JarFile
import java.util.logging.Logger
import kotlin.io.path.deleteIfExists
import kotlin.io.path.extension
import kotlin.io.path.getLastModifiedTime
import kotlin.io.path.isRegularFile
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name

/**
 * Loads engine JARs from the engine directory.
 *
 * The provider copies each JAR to a staging directory before it loads it. Thus
 * an operator can replace the JAR in the engine directory while the engine
 * runs: the class loader reads only its own copy.
 *
 * @param directory The directory that contains the engine JARs.
 * @param host What the loader gives to each engine.
 * @param parentClassLoader The parent of each engine class loader.
 * @param watchCollections Starts to watch the garbage collector.
 */
class JarEngineProvider(
    private val directory: Path,
    private val host: EngineHost,
    private val parentClassLoader: ClassLoader,
    private val logger: Logger,
    private val watchCollections: () -> CollectionWatch = { JvmCollectionWatch() },
) : EngineProvider {
    private val stagingDirectory: Path = directory.resolve(".staged")
    private val unloadedEngines = CopyOnWriteArrayList<UnloadedEngine>()

    override fun cleanUp() {
        if (!Files.isDirectory(stagingDirectory)) return

        stagingDirectory.listDirectoryEntries().forEach { file ->
            try {
                file.deleteIfExists()
            } catch (failure: Exception) {
                logger.warning("Could not delete staged engine ${file.name}: ${failure.message}")
            }
        }
    }

    override suspend fun loadNewest(): LoadedEngine {
        val source = withContext(Dispatchers.IO) { findNewestJar() }
        return load(source)
    }

    override suspend fun reload(engine: LoadedEngine): LoadedEngine {
        check(engine is JarEngine) { "The engine did not come from this provider" }
        return load(
            source = engine.stagedJar,
            sourceName = engine.sourceName,
            host = object : EngineHost by host {
                override val isRollback = true
            },
        )
    }

    override fun leakedEngines(): List<String> {
        unloadedEngines.removeIf { it.classLoader.refersTo(null) }
        return unloadedEngines.filter { it.collectionWatch.isComplete() }.map { it.label }
    }

    private suspend fun load(
        source: Path,
        sourceName: String = source.name,
        host: EngineHost = this.host,
    ): LoadedEngine {
        val stagedJar = withContext(Dispatchers.IO) { stage(source) }
        val classLoader = EngineClassLoader(stagedJar, parentClassLoader)
        try {
            val entrypoint = findEntrypoint(classLoader)
            if (entrypoint.apiVersion != EngineApi.VERSION) {
                throw IncompatibleEngineException(
                    "Engine $sourceName uses engine API version ${entrypoint.apiVersion}, " +
                        "but the loader uses version ${EngineApi.VERSION}. Update the loader JAR and restart the server.",
                )
            }
            val version = withContext(Dispatchers.IO) { readVersion(stagedJar) }
            val prepared = entrypoint.prepare(host)
            return JarEngine(
                prepared = prepared,
                label = "$version ($sourceName)",
                sourceName = sourceName,
                stagedJar = stagedJar,
                classLoader = classLoader,
                onUnload = { label, classLoader ->
                    unloadedEngines += UnloadedEngine(label, WeakReference(classLoader), watchCollections())
                },
            )
        } catch (failure: Throwable) {
            try {
                classLoader.close()
                stagedJar.deleteIfExists()
            } catch (cleanupFailure: Throwable) {
                failure.addSuppressed(cleanupFailure)
            }
            throw failure
        }
    }

    private fun findNewestJar(): Path {
        Files.createDirectories(directory)
        val jars = directory
            .listDirectoryEntries()
            .filter { it.isRegularFile() && it.extension == "jar" }
            .sortedWith(compareBy({ it.getLastModifiedTime() }, { it.name }))

        val newest = jars.lastOrNull()
            ?: throw EngineNotFoundException("No engine JAR in $directory")

        if (jars.size > 1) {
            val others = jars.dropLast(1).joinToString { it.name }
            logger.warning("More than one engine JAR in $directory. Using ${newest.name}, and ignoring: $others")
        }
        return newest
    }

    private fun stage(source: Path): Path {
        Files.createDirectories(stagingDirectory)
        val target = stagingDirectory.resolve("${UUID.randomUUID()}.jar")
        Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING)
        return target
    }

    private fun findEntrypoint(classLoader: ClassLoader): EngineEntrypoint {
        val providers = ServiceLoader
            .load(EngineEntrypoint::class.java, classLoader)
            .stream()
            .filter { it.type().classLoader === classLoader }
            .toList()

        val provider = providers.singleOrNull()
            ?: throw IncompatibleEngineException(
                "The engine JAR must declare exactly one ${EngineEntrypoint::class.java.name}, but it declares ${providers.size}",
            )
        return provider.get()
    }

    private fun readVersion(jar: Path): String = JarFile(jar.toFile()).use { file ->
        file.manifest
            ?.mainAttributes
            ?.getValue("Implementation-Version")
            ?: "unknown version"
    }

    private class UnloadedEngine(
        val label: String,
        val classLoader: WeakReference<ClassLoader>,
        val collectionWatch: CollectionWatch,
    )

    private class JarEngine(
        override val prepared: PreparedEngine,
        override val label: String,
        val sourceName: String,
        val stagedJar: Path,
        private val classLoader: EngineClassLoader,
        private val onUnload: (label: String, classLoader: ClassLoader) -> Unit,
    ) : LoadedEngine {
        override fun closeClassLoader() {
            onUnload(label, classLoader)
            classLoader.close()
        }

        override fun deleteFiles() {
            stagedJar.deleteIfExists()
        }
    }
}

class EngineNotFoundException(
    message: String,
) : Exception(message)

class IncompatibleEngineException(
    message: String,
) : Exception(message)
