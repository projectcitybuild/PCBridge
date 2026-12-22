package com.projectcitybuild.pcbridge.runtime.state.store

import com.google.gson.JsonElement
import com.google.gson.reflect.TypeToken
import com.projectcitybuild.pcbridge.core.filestorage.JsonFileStorage
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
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

    private fun store(file: File) = Store(
        file = file,
        fileStorage = JsonFileStorage(
            typeToken = object : TypeToken<Map<String, JsonElement>>() {},
        ),
    )
}
