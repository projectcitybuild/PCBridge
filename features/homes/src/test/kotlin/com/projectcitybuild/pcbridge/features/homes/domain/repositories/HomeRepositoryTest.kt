package com.projectcitybuild.pcbridge.features.homes.domain.repositories

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerHomeNameIndex200ResponseInner
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.HomeHttpService
import com.projectcitybuild.pcbridge.core.testsupport.apiHome
import com.projectcitybuild.pcbridge.features.homes.domain.data.toDomain
import kotlinx.coroutines.test.runTest
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.entity.Player
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.io.IOException
import java.util.UUID

class HomeRepositoryTest {
    private val service = mock<HomeHttpService>()
    private val repository = HomeRepository(service)
    private val owner = player()
    private val otherPlayer = player()

    @Test
    fun `players cannot reach the homes of other players`() = runTest {
        givenHomes(owner, 1 to "Cabin")
        givenHomes(otherPlayer)
        repository.names(owner.uniqueId)

        assertThrows<IllegalStateException> { repository.get(otherPlayer.uniqueId, "Cabin") }
        assertThrows<IllegalStateException> { repository.delete(otherPlayer, "Cabin") }
        assertThrows<IllegalStateException> { repository.move("Cabin", location(), otherPlayer) }

        verify(service, never()).get(any(), any())
        verify(service, never()).delete(any(), any())
    }

    @Test
    fun `a new home is found by name without another names request`() = runTest {
        givenHomes(owner, 1 to "Cabin")
        repository.names(owner.uniqueId)
        val castle = home(2, "Castle")
        whenever(service.create(eq(owner.uniqueId), eq("Castle"), eq(worldUUID), any(), any(), any(), any(), any())).thenReturn(castle)
        whenever(service.get(owner.uniqueId, 2)).thenReturn(castle)

        repository.create("Castle", location(), owner)

        assertEquals(castle.toDomain(), repository.get(owner.uniqueId, "castle"))
        assertEquals(listOf("Cabin", "Castle"), names(owner))
    }

    @Test
    fun `a renamed home keeps its position and is only found by its new name`() = runTest {
        givenHomes(owner, 1 to "Cabin", 2 to "Castle")
        val original = home(1, "Cabin")
        whenever(service.get(owner.uniqueId, 1)).thenReturn(original)
        whenever(
            service.update(
                id = 1,
                playerUUID = owner.uniqueId,
                name = "Lodge",
                worldUuid = UUID.fromString(original.worldUuid),
                x = original.x,
                y = original.y,
                z = original.z,
                pitch = original.pitch.toFloat(),
                yaw = original.yaw.toFloat(),
            ),
        ).thenReturn(original.copy(name = "Lodge"))
        repository.names(owner.uniqueId)

        repository.rename(1, "Lodge", owner)

        assertEquals(listOf("Lodge", "Castle"), names(owner))
        assertThrows<IllegalStateException> { repository.get(owner.uniqueId, "Cabin") }
    }

    @Test
    fun `a home stays available until the API deletes it`() = runTest {
        givenHomes(owner, 1 to "Cabin", 2 to "Castle")
        whenever(service.delete(owner.uniqueId, 1)).thenAnswer { throw IOException("offline") }.thenReturn(Unit)

        assertThrows<IOException> { repository.delete(owner, "Cabin") }
        assertEquals(listOf("Cabin", "Castle"), names(owner))

        repository.delete(owner, "Cabin")
        assertEquals(listOf("Castle"), names(owner))
    }

    private suspend fun names(player: Player) = repository.names(player.uniqueId).map { it.name }

    private suspend fun givenHomes(
        player: Player,
        vararg homes: Pair<Int, String>,
    ) {
        whenever(service.names(player.uniqueId))
            .thenReturn(homes.map { (id, name) -> MinecraftPlayerHomeNameIndex200ResponseInner(id, name) })
            .thenThrow(IllegalStateException("Expected cached home names"))
    }

    private val worldUUID = UUID.randomUUID()

    private fun player() = mock<Player>().also { whenever(it.uniqueId).thenReturn(UUID.randomUUID()) }

    private fun location(): Location {
        val world = mock<World>()
        whenever(world.uid).thenReturn(worldUUID)
        return Location(world, 1.0, 2.0, 3.0)
    }

    private fun home(
        id: Int,
        name: String,
    ) = apiHome(id = id, name = name, worldName = "nether")
}
