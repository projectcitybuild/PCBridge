package com.projectcitybuild.pcbridge.features.cosmetics.visibility

import com.projectcitybuild.pcbridge.features.cosmetics.settings.CosmeticSettings
import org.bukkit.GameMode
import org.bukkit.entity.Player
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.util.UUID

class CosmeticAudienceTest {
    private val settings = mock<CosmeticSettings>()
    private val audience = CosmeticAudience(settings)
    private val wearer = player()
    private val viewer = player()

    private fun player() = mock<Player>().also {
        whenever(it.uniqueId).thenReturn(UUID.randomUUID())
        whenever(it.isOnline).thenReturn(true)
        whenever(it.gameMode).thenReturn(GameMode.CREATIVE)
    }

    @BeforeEach
    fun setUp() {
        whenever(settings.showsOthers(any())).thenReturn(true)
        whenever(wearer.trackedBy).thenReturn(setOf(viewer))
        whenever(viewer.canSee(wearer)).thenReturn(true)
    }

    @Test
    fun `the player and the players near them see the cosmetics`() {
        assertEquals(setOf(wearer, viewer), audience.viewersOf(wearer).toSet())
    }

    @Test
    fun `a cosmetic does not show a player who is vanished for the viewer`() {
        whenever(viewer.canSee(wearer)).thenReturn(false)

        assertEquals(listOf(wearer), audience.viewersOf(wearer))
    }

    @Test
    fun `a player who hides the effects of others sees only their own`() {
        whenever(settings.showsOthers(viewer.uniqueId)).thenReturn(false)
        whenever(settings.showsOthers(wearer.uniqueId)).thenReturn(false)

        assertEquals(listOf(wearer), audience.viewersOf(wearer))
    }

    @Test
    fun `a cosmetic does not show an invisible player or a spectator`() {
        whenever(wearer.isInvisible).thenReturn(true)
        assertEquals(emptyList<Player>(), audience.viewersOf(wearer))

        whenever(wearer.isInvisible).thenReturn(false)
        whenever(wearer.gameMode).thenReturn(GameMode.SPECTATOR)
        assertEquals(emptyList<Player>(), audience.viewersOf(wearer))
    }
}
