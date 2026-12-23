package com.projectcitybuild.pcbridge.app.paperplugin.engine

import com.projectcitybuild.pcbridge.app.engineapi.EngineApi
import com.projectcitybuild.pcbridge.app.engineapi.EngineCommand
import com.projectcitybuild.pcbridge.app.engineapi.EngineEntrypoint
import com.projectcitybuild.pcbridge.app.engineapi.EngineHandover
import com.projectcitybuild.pcbridge.app.engineapi.EngineHost
import com.projectcitybuild.pcbridge.app.engineapi.PreparedEngine
import com.projectcitybuild.pcbridge.app.engineapi.RetainedResources
import com.projectcitybuild.pcbridge.app.engineapi.StopReason
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.bukkit.plugin.java.JavaPlugin
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import org.mockito.kotlin.mock
import java.lang.ref.Reference
import java.lang.ref.WeakReference
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.FileTime
import java.util.concurrent.CountDownLatch
import java.util.jar.Attributes
import java.util.jar.JarEntry
import java.util.jar.JarOutputStream
import java.util.jar.Manifest
import java.util.logging.Logger
import kotlin.io.path.deleteExisting
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.outputStream
import kotlin.reflect.KClass

class JarEngineProviderTest {
    @TempDir
    lateinit var directory: Path

    private val provider by lazy {
        JarEngineProvider(
            directory = directory,
            // A mock keeps the callers of its functions in memory, thus it would
            // keep the engine.
            host = object : EngineHost {
                override val plugin = mock<JavaPlugin>()
                override val retainedResources = mock<RetainedResources>()
                override val isRollback = false
            },
            parentClassLoader = LoaderWithoutEngines(javaClass.classLoader),
            logger = Logger.getAnonymousLogger().apply { useParentHandlers = false },
            watchCollections = { CollectionWatch { isMemoryCollected } },
        )
    }
    private var isMemoryCollected = false

    @Test
    fun `loads the most recent engine from its own class loader`() = runTest {
        writeJar("a-new.jar", version = "2.0", modifiedAt = 2_000)
        writeJar("z-old.jar", version = "1.0", modifiedAt = 1_000)

        val engine = provider.loadNewest()

        assertTrue("2.0" in engine.label, engine.label)
        assertNotSame(FixtureEntrypoint::class.java.classLoader, engine.prepared.javaClass.classLoader)
        engine.release()
    }

    @Test
    fun `reload uses the version that ran before, not the JAR that replaced it`() = runTest {
        writeJar("engine.jar", version = "1.0", modifiedAt = 1_000)
        val old = provider.loadNewest()
        directory.resolve("engine.jar").deleteExisting()
        writeJar("engine.jar", version = "2.0", modifiedAt = 2_000)
        old.closeClassLoader()

        val restored = provider.reload(old)

        assertTrue("1.0" in restored.label, restored.label)
        // The engine must know that no engine is active while it prepares.
        assertEquals(mapOf("isRollback" to "false"), old.prepared.handover().values)
        assertEquals(mapOf("isRollback" to "true"), restored.prepared.handover().values)
        assertNotSame(old.prepared.javaClass.classLoader, restored.prepared.javaClass.classLoader)
        restored.release()
        old.deleteFiles()
        assertEquals(emptyList<Path>(), stagedFiles())
    }

    @Test
    fun `refuses an engine with a different API version and removes its staged copy`() = runTest {
        writeJar("engine.jar", entrypoint = IncompatibleFixtureEntrypoint::class)

        assertThrows<IncompatibleEngineException> { provider.loadNewest() }

        assertEquals(emptyList<Path>(), stagedFiles())
    }

    @Test
    fun `refuses a JAR without an entry point and removes its staged copy`() = runTest {
        writeJar("engine.jar", entrypoint = null)

        assertThrows<IncompatibleEngineException> { provider.loadNewest() }

        assertEquals(emptyList<Path>(), stagedFiles())
    }

    @Test
    fun `reports a missing engine JAR`() = runTest {
        assertThrows<EngineNotFoundException> { provider.loadNewest() }
    }

    /**
     * The thread pools of the server and of the coroutines continue to run after
     * a hot reload. Engine code can cause them to make a thread.
     */
    @Test
    fun `a shared thread that engine code started does not keep the engine in memory`() {
        writeJar("engine.jar")
        SharedThreads().use { threads ->
            val classLoader = startAndReleaseEngine(threads)

            assertTrue(classLoader.isClearedByGarbageCollector())
            isMemoryCollected = true
            assertEquals(emptyList<String>(), provider.leakedEngines())
        }
    }

    @Test
    fun `an unloaded engine that something still uses is a leak after a full garbage collection`() = runTest {
        writeJar("engine.jar", version = "1.0")
        val engine = provider.loadNewest()
        assertEquals(emptyList<String>(), provider.leakedEngines())

        engine.release()
        assertEquals(emptyList<String>(), provider.leakedEngines())

        isMemoryCollected = true
        val leaked = provider.leakedEngines()
        assertTrue("1.0" in leaked.single(), "$leaked")
        Reference.reachabilityFence(engine)
    }

    // The coroutine ends before the test continues. Thus the stack has no
    // reference to the engine.
    private fun startAndReleaseEngine(threads: SharedThreads): WeakReference<ClassLoader> = runBlocking {
        val engine = provider.loadNewest()
        SharedThreads.current = threads
        engine.prepared.start(handover = null)
        assertTrue(threads.isStarted)
        val classLoader = WeakReference(engine.prepared.javaClass.classLoader)
        engine.release()
        classLoader
    }

    private fun WeakReference<*>.isClearedByGarbageCollector(): Boolean {
        repeat(50) {
            System.gc()
            if (refersTo(null)) return true
            Thread.sleep(20)
        }
        return false
    }

    private fun LoadedEngine.release() {
        closeClassLoader()
        deleteFiles()
    }

    private fun stagedFiles(): List<Path> = directory.resolve(".staged").listDirectoryEntries()

    private fun writeJar(
        name: String,
        version: String = "1.0",
        modifiedAt: Long = 1_000,
        entrypoint: KClass<out EngineEntrypoint>? = FixtureEntrypoint::class,
    ) {
        val manifest = Manifest().apply {
            mainAttributes[Attributes.Name.MANIFEST_VERSION] = "1.0"
            mainAttributes[Attributes.Name.IMPLEMENTATION_VERSION] = version
        }
        val jar = directory.resolve(name)
        JarOutputStream(jar.outputStream(), manifest).use { output ->
            if (entrypoint != null) {
                output.putNextEntry(JarEntry("META-INF/services/${EngineEntrypoint::class.java.name}"))
                output.write(entrypoint.java.name.toByteArray())
                output.closeEntry()
            }
            fixtureClasses.forEach { type ->
                val path = type.java.name.replace('.', '/') + ".class"
                output.putNextEntry(JarEntry(path))
                type.java.classLoader.getResourceAsStream(path)!!.use { it.copyTo(output) }
                output.closeEntry()
            }
        }
        Files.setLastModifiedTime(jar, FileTime.fromMillis(modifiedAt))
    }

    /**
     * Acts as the class loader of the loader plugin: it has the engine API, but
     * not the classes of an engine.
     */
    private class LoaderWithoutEngines(
        parent: ClassLoader,
    ) : ClassLoader(parent) {
        override fun loadClass(
            name: String,
            resolve: Boolean,
        ): Class<*> {
            if (fixtureClasses.any { it.java.name == name }) throw ClassNotFoundException(name)
            return super.loadClass(name, resolve)
        }
    }

    private companion object {
        val fixtureClasses = listOf(
            FixtureEntrypoint::class,
            IncompatibleFixtureEntrypoint::class,
            FixtureEngine::class,
        )
    }
}

/**
 * Acts as a thread pool that the engines share. The engine class loader does not
 * load this class.
 */
internal class SharedThreads : AutoCloseable {
    private val stop = CountDownLatch(1)
    private var thread: Thread? = null

    val isStarted: Boolean
        get() = thread?.isAlive == true

    fun startThread() {
        thread = Thread { stop.await() }.apply {
            isDaemon = true
            start()
        }
    }

    override fun close() {
        stop.countDown()
        current = null
    }

    companion object {
        var current: SharedThreads? = null
    }
}

internal class FixtureEntrypoint : EngineEntrypoint {
    override val apiVersion = EngineApi.VERSION

    override suspend fun prepare(host: EngineHost): PreparedEngine = FixtureEngine(host.isRollback)
}

internal class IncompatibleFixtureEntrypoint : EngineEntrypoint {
    override val apiVersion = EngineApi.VERSION + 1

    override suspend fun prepare(host: EngineHost): PreparedEngine = FixtureEngine(host.isRollback)
}

internal class FixtureEngine(
    private val isRollback: Boolean,
) : PreparedEngine {
    override val commands = emptyList<EngineCommand>()

    override suspend fun start(handover: EngineHandover?) {
        SharedThreads.current?.startThread()
    }

    override suspend fun stop(reason: StopReason) = Unit

    override fun handover() = EngineHandover(mapOf("isRollback" to isRollback.toString()))

    override fun discard() = Unit
}
