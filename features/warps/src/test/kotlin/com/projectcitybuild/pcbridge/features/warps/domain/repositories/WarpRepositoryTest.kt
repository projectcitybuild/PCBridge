package com.projectcitybuild.pcbridge.features.warps.domain.repositories

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.Warp
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftBuildNameIndex200ResponseInner
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.WarpHttpService
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.io.IOException

class WarpRepositoryTest {
    private val service = mock<WarpHttpService>()
    private val repository = WarpRepository(service).also {
        it.setNames(
            listOf(
                MinecraftBuildNameIndex200ResponseInner(1, "Market"),
                MinecraftBuildNameIndex200ResponseInner(2, "Spawn"),
            ),
        )
    }

    @Test
    fun `a renamed warp keeps its position and is only found by its new name`() = runTest {
        val market = Warp(1, "Market", "nether", 10.0, 70.0, -5.0, 15f, 45f)
        val bazaar = market.copy(name = "Bazaar")
        whenever(service.get(1)).thenReturn(market)
        whenever(service.update(1, "Bazaar", "nether", 10.0, 70.0, -5.0, 15f, 45f)).thenReturn(bazaar)

        repository.rename(1, "Bazaar")

        assertEquals(listOf("Bazaar", "Spawn"), names())
        assertThrows<IllegalStateException> { repository.get("Market") }
        whenever(service.get(1)).thenReturn(bazaar)
        assertEquals(bazaar, repository.get("bazaar"))
    }

    @Test
    fun `a warp stays available until the API deletes it`() = runTest {
        whenever(service.delete(1)).thenAnswer { throw IOException("offline") }.thenReturn(Unit)

        assertThrows<IOException> { repository.delete("Market") }
        assertEquals(listOf("Market", "Spawn"), names())

        repository.delete("Market")
        assertEquals(listOf("Spawn"), names())
    }

    private suspend fun names() = repository.names().map { it.name }
}
