package com.projectcitybuild.pcbridge.features.warps.domain.repositories

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.PaginatedList
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftWarpNameData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.WarpHttpService
import com.projectcitybuild.pcbridge.core.testsupport.apiWarp
import com.projectcitybuild.pcbridge.features.warps.domain.data.Warp
import com.projectcitybuild.pcbridge.features.warps.domain.data.toDomain
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.mockito.kotlin.whenever
import java.io.IOException
import java.util.UUID

class WarpRepositoryTest {
    private val worldUUID = UUID.fromString("00000000-0000-0000-0000-000000000001")
    private val service = mock<WarpHttpService>()
    private val repository = WarpRepository(service)

    init {
        service.stub {
            onBlocking { names() } doReturn listOf(
                MinecraftWarpNameData(1, "Market"),
                MinecraftWarpNameData(2, "Spawn"),
            )
        }
    }

    @Test
    fun `a renamed warp keeps its position and is only found by its new name`() = runTest {
        val market = apiWarp(id = 1, name = "Market", worldName = "nether")
        val bazaar = market.copy(name = "Bazaar")
        whenever(service.get(1)).thenReturn(market)
        whenever(service.update(1, "Bazaar", worldUUID, 10.0, 70.0, -5.0, 15f, 45f)).thenReturn(bazaar)

        repository.rename(1, "Bazaar")

        assertEquals(listOf("Bazaar", "Spawn"), names())
        assertThrows<IllegalStateException> { repository.get("Market") }
        whenever(service.get(1)).thenReturn(bazaar)
        assertEquals(bazaar.toDomain(), repository.get("bazaar"))
    }

    @Test
    fun `a warp stays available until the API deletes it`() = runTest {
        whenever(service.delete(1)).thenAnswer { throw IOException("offline") }.thenReturn(Unit)

        assertThrows<IOException> { repository.delete("Market") }
        assertEquals(listOf("Market", "Spawn"), names())

        repository.delete("Market")
        assertEquals(listOf("Spawn"), names())
    }

    @Test
    fun `a warp has the position from the API`() = runTest {
        whenever(service.get(1)).thenReturn(
            apiWarp(id = 1, name = "Market", worldName = "nether", x = 1.5, y = 64.0, z = -2.5, pitch = "-12.5", yaw = "179.25"),
        )

        assertEquals(
            Warp(
                id = 1,
                name = "Market",
                worldUuid = worldUUID,
                worldName = "nether",
                x = 1.5,
                y = 64.0,
                z = -2.5,
                pitch = -12.5f,
                yaw = 179.25f,
            ),
            repository.get("Market"),
        )
    }

    @Test
    fun `a page of warps keeps its page numbers`() = runTest {
        val market = apiWarp(id = 1, name = "Market")
        whenever(service.all(page = 2, size = 5)).thenReturn(PaginatedList(listOf(market), 2, 5, 6, 6))

        assertEquals(PaginatedList(listOf(market.toDomain()), 2, 5, 6, 6), repository.all(page = 2, size = 5))
    }

    private suspend fun names() = repository.names().map { it.name }
}
