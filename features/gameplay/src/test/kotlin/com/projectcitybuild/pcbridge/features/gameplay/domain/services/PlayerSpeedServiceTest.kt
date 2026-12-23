package com.projectcitybuild.pcbridge.features.gameplay.domain.services

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.PlayerHttpService
import com.projectcitybuild.pcbridge.core.testsupport.apiBuildOwner
import com.projectcitybuild.pcbridge.features.gameplay.domain.data.SpeedType
import kotlinx.coroutines.test.runTest
import org.bukkit.entity.Player
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.Mockito.mock
import org.mockito.kotlin.any
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.util.UUID

class PlayerSpeedServiceTest {
    private val uuid = UUID.randomUUID()
    private val player = mock(Player::class.java).also {
        whenever(it.uniqueId).thenReturn(uuid)
        whenever(it.isOnline).thenReturn(true)
    }
    private val http = mock(PlayerHttpService::class.java)
    private val service = PlayerSpeedService(http)

    @Test
    fun `saves a new speed and applies it`() = runTest {
        service.set(player, SpeedType.FLY, 10.0)

        verify(http).setFlySpeed(uuid, 10.0)
        verify(player).flySpeed = 1f
    }

    @Test
    fun `keeps the current speed if PCB does not save the new one`() = runTest {
        whenever(http.setWalkSpeed(uuid, 10.0)).thenThrow(IllegalStateException("offline"))

        assertThrows<IllegalStateException> { service.set(player, SpeedType.WALK, 10.0) }

        verify(player, never()).walkSpeed = any()
    }

    @Test
    fun `restores both saved speeds`() = runTest {
        whenever(http.get(uuid)).thenReturn(apiBuildOwner("Alex").copy(flySpeed = 10.0, walkSpeed = 0.5))

        service.restore(player)

        verify(player).flySpeed = 1f
        verify(player).walkSpeed = 0.1f
    }
}
