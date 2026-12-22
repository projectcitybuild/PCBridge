package com.projectcitybuild.pcbridge.features.builds.domain.repositories

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.Build
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftBuildNameIndex200ResponseInner
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.BuildHttpService
import com.projectcitybuild.pcbridge.features.builds.domain.data.EditableBuildField
import kotlinx.coroutines.test.runTest
import org.bukkit.entity.Player
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.io.IOException
import java.time.LocalDateTime
import java.util.UUID

class BuildRepositoryTest {
    private val service = mock<BuildHttpService>()
    private val repository = BuildRepository(service)
    private val player = mock<Player>().also { whenever(it.uniqueId).thenReturn(UUID.randomUUID()) }

    @Test
    fun `a renamed build is only found by its new name`() = runTest {
        givenBuilds(1 to "Tower", 2 to "Castle")
        val keep = build(1, "Keep")
        whenever(
            service.set(id = 1, playerUUID = player.uniqueId, name = "Keep", description = null, lore = null),
        ).thenReturn(keep)
        whenever(service.get(1)).thenReturn(keep)
        repository.names()

        repository.set(1, player, EditableBuildField.NAME, "Keep")

        assertEquals(setOf("Keep", "Castle"), repository.names().toSet())
        assertEquals(keep, repository.get("Keep"))
        assertNull(repository.get("Tower"))
    }

    @Test
    fun `editing one field leaves the other fields unchanged`() = runTest {
        givenBuilds(1 to "Tower")
        val updated = build(1, "Tower")
        // The API ignores null fields
        whenever(
            service.set(id = 1, playerUUID = player.uniqueId, name = null, description = null, lore = "A legend"),
        ).thenReturn(updated)

        assertEquals(updated, repository.set(1, player, EditableBuildField.LORE, "A legend"))
        assertEquals(listOf("Tower"), repository.names())
    }

    @Test
    fun `a build stays available until the API deletes it`() = runTest {
        givenBuilds(1 to "Tower", 2 to "Castle")
        whenever(service.delete(1, player.uniqueId)).thenAnswer { throw IOException("offline") }.thenReturn(Unit)

        assertThrows<IOException> { repository.delete("Tower", player) }
        assertEquals(setOf("Tower", "Castle"), repository.names().toSet())

        repository.delete("Tower", player)
        assertEquals(listOf("Castle"), repository.names())
    }

    private suspend fun givenBuilds(vararg builds: Pair<Int, String>) {
        whenever(service.names()).thenReturn(
            builds.map { (id, name) -> MinecraftBuildNameIndex200ResponseInner(id, name) },
        )
    }

    private fun build(
        id: Int,
        name: String,
    ) = Build(
        id = id,
        name = name,
        description = null,
        lore = null,
        votes = 0,
        world = "world",
        x = 0.0,
        y = 0.0,
        z = 0.0,
        pitch = 0f,
        yaw = 0f,
        createdAt = LocalDateTime.MIN,
        updatedAt = LocalDateTime.MIN,
        player = null,
    )
}
