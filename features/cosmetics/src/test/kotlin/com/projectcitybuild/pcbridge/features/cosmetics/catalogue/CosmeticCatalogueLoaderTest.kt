package com.projectcitybuild.pcbridge.features.cosmetics.catalogue

import com.google.gson.reflect.TypeToken
import com.projectcitybuild.pcbridge.core.filestorage.FileStorage
import com.projectcitybuild.pcbridge.core.filestorage.JsonFileStorage
import com.projectcitybuild.pcbridge.platform.paper.scheduling.SpigotTimer
import com.projectcitybuild.pcbridge.runtime.lifecycle.StartReason
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.mockito.kotlin.mock
import java.io.File
import java.io.IOException
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class CosmeticCatalogueLoaderTest {
    @TempDir
    lateinit var folder: File

    private val slot = CosmeticSlot("trail", "Trail") { it.integer("count", 1..8) }
    private val definition = cosmeticDefinition("trail.flame", """{"count": 2}""")

    private inner class Engine(
        scope: TestScope,
        var fetch: () -> List<CosmeticDefinition>,
        fileStorage: FileStorage<List<CosmeticDefinition>> = JsonFileStorage(object : TypeToken<List<CosmeticDefinition>>() {}),
    ) {
        val catalogue = CosmeticCatalogue(listOf(slot))
        val timer = SpigotTimer(mock(), StandardTestDispatcher(scope.testScheduler), mock())
        val loader = CosmeticCatalogueLoader(
            catalogue = catalogue,
            fetch = { fetch() },
            file = folder.resolve("cache/cosmetics.json"),
            fileStorage = fileStorage,
            timer = timer,
        )
    }

    private val unavailable = { throw IOException("PCB is not available") }

    @Test
    fun `players keep their cosmetics when the server starts and PCB is not available`() = runTest {
        Engine(this, fetch = { listOf(definition) }).loader.refresh()

        val engine = Engine(this, fetch = unavailable)
        engine.loader.start(StartReason.SERVER_START)
        runCurrent()

        assertEquals(2, engine.catalogue.find("trail.flame")?.style)
        engine.timer.shutdown()
    }

    @Test
    fun `tries again soon if PCB was not available, and later finds a change whose event was lost`() = runTest {
        // A real file does not use the virtual time
        val engine = Engine(this, fetch = unavailable, fileStorage = mock())
        engine.loader.start(StartReason.SERVER_START)
        runCurrent()
        assertEquals(emptyList<Any>(), engine.catalogue.current.all)

        engine.fetch = { listOf(definition) }
        advanceTimeBy(61.seconds)
        assertEquals(2, engine.catalogue.find("trail.flame")?.style)

        engine.fetch = { listOf(cosmeticDefinition("trail.flame", """{"count": 3}""")) }
        advanceTimeBy(15.minutes)
        assertEquals(3, engine.catalogue.find("trail.flame")?.style)
        engine.timer.shutdown()
    }

    @Test
    fun `starts with a damaged file`() = runTest {
        folder.resolve("cache").mkdirs()
        folder.resolve("cache/cosmetics.json").writeText("[{")

        val engine = Engine(this, fetch = { listOf(definition) })
        engine.loader.start(StartReason.SERVER_START)
        engine.loader.refresh()

        assertEquals(2, engine.catalogue.find("trail.flame")?.style)
        engine.timer.shutdown()
    }
}
