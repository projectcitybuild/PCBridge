package com.projectcitybuild.pcbridge.features.cosmetics.visibility

import org.bukkit.entity.Player
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

class ViewerSetTest {
    private val viewers = ViewerSet()

    private fun player(
        entityId: Int,
        isOnline: Boolean = true,
    ) = mock<Player>().also {
        whenever(it.entityId).thenReturn(entityId)
        whenever(it.isOnline).thenReturn(isOnline)
    }

    @Test
    fun `finds only the difference to the last update`() {
        val first = player(1)
        val second = player(2)
        viewers.update(listOf(first))

        val change = viewers.update(listOf(first, second))
        assertEquals(listOf(second), change.added)
        assertEquals(emptyList<Player>(), change.removed)

        assertEquals(listOf(first), viewers.update(listOf(second)).removed)
    }

    @Test
    fun `a player who connected again between two updates receives everything again`() {
        val before = player(1)
        viewers.update(listOf(before))
        whenever(before.isOnline).thenReturn(false)
        val after = player(2)

        val change = viewers.update(listOf(after))

        assertEquals(listOf(after), change.added)
        assertEquals(emptyList<Player>(), change.removed)
    }
}
