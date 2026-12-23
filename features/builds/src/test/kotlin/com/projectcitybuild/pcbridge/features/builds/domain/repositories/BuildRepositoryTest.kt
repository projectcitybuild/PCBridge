package com.projectcitybuild.pcbridge.features.builds.domain.repositories

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftBuildNameIndex200ResponseInner
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.BuildHttpService
import com.projectcitybuild.pcbridge.core.testsupport.apiBuild
import com.projectcitybuild.pcbridge.core.testsupport.apiBuildOwner
import com.projectcitybuild.pcbridge.features.builds.domain.data.Build
import com.projectcitybuild.pcbridge.features.builds.domain.data.EditableBuildField
import com.projectcitybuild.pcbridge.features.builds.domain.data.toDomain
import kotlinx.coroutines.test.runTest
import org.bukkit.entity.Player
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.io.IOException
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
        assertEquals(keep.toDomain(), repository.get("Keep"))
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

        assertEquals(updated.toDomain(), repository.set(1, player, EditableBuildField.LORE, "A legend"))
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

    @Test
    fun `a build has the details from the API`() = runTest {
        givenBuilds(1 to "Tower")
        whenever(service.get(1)).thenReturn(
            apiBuild(
                id = 1,
                name = "Tower",
                description = "Tall",
                lore = "Old",
                votes = 3,
                world = "nether",
                x = 1.5,
                y = 64.0,
                z = -2.5,
                pitch = "-12.5",
                yaw = "179.25",
                player = apiBuildOwner(alias = "builder"),
            ),
        )

        assertEquals(
            Build(
                id = 1,
                name = "Tower",
                description = "Tall",
                lore = "Old",
                votes = 3,
                ownerName = "builder",
                world = "nether",
                x = 1.5,
                y = 64.0,
                z = -2.5,
                pitch = -12.5f,
                yaw = 179.25f,
            ),
            repository.get("Tower"),
        )
    }

    private suspend fun givenBuilds(vararg builds: Pair<Int, String>) {
        whenever(service.names()).thenReturn(
            builds.map { (id, name) -> MinecraftBuildNameIndex200ResponseInner(id, name) },
        )
    }

    private fun build(
        id: Int,
        name: String,
    ) = apiBuild(id = id, name = name)
}
