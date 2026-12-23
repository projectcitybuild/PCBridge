package com.projectcitybuild.pcbridge.runtime.state.store

import com.google.gson.JsonElement
import com.google.gson.reflect.TypeToken
import com.projectcitybuild.pcbridge.core.filestorage.JsonFileStorage
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class StoreTest {
    @TempDir
    lateinit var tempDirectory: File

    @Test
    fun `failed hydration cannot replace existing persisted content`() = runTest {
        val file = tempDirectory.resolve("state.json")
        val original = "{invalid-json"
        file.writeText(original)
        val store = store(file)

        assertTrue(runCatching { store.hydrate() }.exceptionOrNull() is RuntimeException)
        assertTrue(runCatching { store.persist() }.exceptionOrNull() is IllegalStateException)

        assertEquals(original, file.readText())
    }

    @Test
    fun `concurrent mutations are all persisted`() = runTest {
        val file = tempDirectory.resolve("state.json")
        val counter = featureStateKey("counter", 0)
        val other = featureStateKey("other", 0)
        val store = store(file)
        store.hydrate()

        coroutineScope {
            repeat(200) {
                launch { store.mutate(counter) { it + 1 } }
                launch { store.mutate(other) { it + 1 } }
            }
        }
        store.persist()

        val restored = store(file)
        restored.hydrate()
        assertEquals(200, restored.state(counter))
        assertEquals(200, restored.state(other))
    }

    @Test
    fun `persistIfChanged saves a change and does not write again without a new change`() = runTest {
        val file = tempDirectory.resolve("state.json")
        val counter = featureStateKey("counter", 0)
        val store = store(file)
        store.hydrate()

        store.persistIfChanged()
        assertFalse(file.exists())

        store.mutate(counter) { 1 }
        store.persistIfChanged()
        assertEquals(1, savedValue(file, counter))

        file.delete()
        store.persistIfChanged()
        assertFalse(file.exists())
    }

    @Test
    fun `state that was hydrated is not a change`() = runTest {
        val file = tempDirectory.resolve("state.json")
        file.writeText("""{"counter":3}""")
        val store = store(file)
        store.hydrate()
        file.delete()

        store.persistIfChanged()

        assertFalse(file.exists())
    }

    @Test
    fun `a change is saved later when a save fails`() = runTest {
        // A file in the place of the parent directory makes the save fail.
        val parent = tempDirectory.resolve("cache").apply { writeText("") }
        val file = parent.resolve("state.json")
        val counter = featureStateKey("counter", 0)
        val store = store(file)
        store.hydrate()
        store.mutate(counter) { 1 }
        assertTrue(runCatching { store.persistIfChanged() }.isFailure)

        parent.delete()
        store.persistIfChanged()

        assertEquals(1, savedValue(file, counter))
    }

    @Test
    fun `a closed store cannot replace the state of the next engine`() = runTest {
        val file = tempDirectory.resolve("state.json")
        val counter = featureStateKey("counter", 0)
        val previous = store(file)
        previous.hydrate()
        previous.mutate(counter) { 1 }
        previous.persist()
        previous.close()
        val next = store(file)
        next.hydrate()
        next.mutate(counter) { 2 }
        next.persist()

        previous.mutate(counter) { 10 }
        assertTrue(runCatching { previous.persist() }.exceptionOrNull() is IllegalStateException)
        assertTrue(runCatching { previous.persistIfChanged() }.exceptionOrNull() is IllegalStateException)

        assertEquals(2, savedValue(file, counter))
    }

    private suspend fun savedValue(
        file: File,
        key: FeatureStateKey<Int>,
    ): Int = store(file).apply { hydrate() }.state(key)

    private fun store(file: File) = Store(
        file = file,
        fileStorage = JsonFileStorage(
            typeToken = object : TypeToken<Map<String, JsonElement>>() {},
        ),
    )
}
