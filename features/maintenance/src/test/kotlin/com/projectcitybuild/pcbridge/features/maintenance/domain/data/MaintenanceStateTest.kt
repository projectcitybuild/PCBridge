package com.projectcitybuild.pcbridge.features.maintenance.domain.data

import com.google.gson.JsonElement
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import com.projectcitybuild.pcbridge.core.filestorage.JsonFileStorage
import com.projectcitybuild.pcbridge.runtime.state.store.Store
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class MaintenanceStateTest {
    @TempDir
    lateinit var tempDirectory: File

    @Test
    fun `reads and persists maintenance as an object`() = runBlocking {
        val file = tempDirectory.resolve("server_state.json")
        file.writeText("""{"maintenance":{"enabled":true}}""")

        val store = store(file)
        store.hydrate()

        assertEquals(MaintenanceState(enabled = true), store.state(maintenanceStateKey))

        store.mutate(maintenanceStateKey) { it.copy(enabled = false) }
        store.persist()

        val savedState = JsonParser.parseString(file.readText()).asJsonObject
        val savedMaintenanceState = savedState.get("maintenance")
        assertTrue(savedMaintenanceState.isJsonObject)
        assertTrue(savedMaintenanceState.asJsonObject.get("enabled").asJsonPrimitive.isBoolean)
        assertEquals(false, savedMaintenanceState.asJsonObject.get("enabled").asBoolean)

        val restoredStore = store(file)
        restoredStore.hydrate()

        assertEquals(MaintenanceState(enabled = false), restoredStore.state(maintenanceStateKey))
    }

    private fun store(file: File) = Store(
        file = file,
        fileStorage = JsonFileStorage(
            typeToken = object : TypeToken<Map<String, JsonElement>>() {},
        ),
    )
}
