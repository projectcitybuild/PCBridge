package com.projectcitybuild.pcbridge.features.cosmetics.photomode.domain

import com.projectcitybuild.pcbridge.core.testsupport.MutableClock
import com.projectcitybuild.pcbridge.features.cosmetics.entities.CosmeticEntities
import com.projectcitybuild.pcbridge.features.cosmetics.entities.CosmeticEntity
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticFrame
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticLoad
import com.projectcitybuild.pcbridge.features.cosmetics.visibility.CosmeticAudience
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.entity.Mannequin
import org.bukkit.entity.Player
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.time.Instant
import kotlin.time.toJavaDuration

class PhotoPosesTest {
    private val start = Instant.parse("2026-05-10T12:00:00Z")
    private val clock = MutableClock(start)
    private val world = mock<World>()
    private val spawned = mutableListOf<Mannequin>()
    private val entities = mock<CosmeticEntities>()
    private val audience = mock<CosmeticAudience>()
    private val photoPoses = PhotoPoses(entities, audience, { _, _, _ -> }, clock)
    private val player = mock<Player>()

    init {
        whenever(player.isOnline).thenReturn(true)
        whenever(audience.isShown(player)).thenReturn(true)
        movePlayerTo(0.0)
        whenever(entities.spawn(any(), eq(Mannequin::class.java), any())).thenAnswer { call ->
            val mannequin = mock<Mannequin>()
            whenever(mannequin.location).thenReturn(call.getArgument(0))
            whenever(mannequin.isValid).thenReturn(true)
            spawned.add(mannequin)
            CosmeticEntity(mannequin, mock()) {}
        }
    }

    private fun movePlayerTo(x: Double) = whenever(player.location).thenAnswer { Location(world, x, 64.0, 0.0) }

    private fun tick() = photoPoses.tick(CosmeticFrame(0, CosmeticLoad.FULL, emptyList()))

    @Test
    fun `a player has one mannequin at a time`() {
        photoPoses.pose(player, PhotoPose.STANDING)
        photoPoses.pose(player, PhotoPose.SNEAKING)

        verify(spawned[0]).remove()
        verify(spawned[1], never()).remove()
        assertTrue(photoPoses.end(player))
        verify(spawned[1]).remove()
        assertFalse(photoPoses.end(player))
    }

    @Test
    fun `a hidden player cannot make a pose, because it shows where they are`() {
        whenever(audience.isShown(player)).thenReturn(false)

        assertFalse(photoPoses.pose(player, PhotoPose.STANDING))
        assertTrue(spawned.isEmpty())
    }

    @Test
    fun `the mannequin goes away at the end of its time`() {
        photoPoses.pose(player, PhotoPose.STANDING)

        clock.current = start + PhotoPoses.DURATION.toJavaDuration() - java.time.Duration.ofMillis(1)
        tick()
        verify(spawned.single(), never()).remove()

        clock.current = start + PhotoPoses.DURATION.toJavaDuration()
        tick()
        verify(spawned.single()).remove()
    }

    @Test
    fun `the mannequin goes away when the player goes too far or leaves`() {
        photoPoses.pose(player, PhotoPose.STANDING)
        movePlayerTo(PhotoPoses.MAX_DISTANCE)
        tick()
        verify(spawned[0], never()).remove()

        movePlayerTo(PhotoPoses.MAX_DISTANCE + 0.1)
        tick()
        verify(spawned[0]).remove()

        photoPoses.pose(player, PhotoPose.STANDING)
        whenever(player.isOnline).thenReturn(false)
        tick()
        verify(spawned[1]).remove()
    }
}
