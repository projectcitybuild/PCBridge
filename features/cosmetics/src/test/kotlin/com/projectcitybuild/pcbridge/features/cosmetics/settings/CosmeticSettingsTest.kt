package com.projectcitybuild.pcbridge.features.cosmetics.settings

import com.google.gson.JsonElement
import com.google.gson.reflect.TypeToken
import com.projectcitybuild.pcbridge.core.filestorage.JsonFileStorage
import com.projectcitybuild.pcbridge.runtime.state.store.Store
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.util.UUID

class CosmeticSettingsTest {
    @TempDir
    lateinit var directory: File

    private suspend fun openStore() = Store(
        file = File(directory, "store.json"),
        fileStorage = JsonFileStorage(object : TypeToken<Map<String, JsonElement>>() {}),
    ).also { it.hydrate() }

    @Test
    fun `the choice of a player stays after a restart, until they change it`() = runTest {
        val player = UUID.randomUUID()
        val other = UUID.randomUUID()
        val store = openStore()
        CosmeticSettings(store).setShowsOthers(player, false)
        store.persist()

        val settings = CosmeticSettings(openStore())
        assertFalse(settings.showsOthers(player))
        assertTrue(settings.showsOthers(other))

        settings.setShowsOthers(player, true)
        assertTrue(settings.showsOthers(player))
    }
}
