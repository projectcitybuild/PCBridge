package com.projectcitybuild.pcbridge.features.bans.hooks.listeners

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionAuthData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionBansData
import com.projectcitybuild.pcbridge.core.testsupport.apiPlayerBan
import com.projectcitybuild.pcbridge.features.bans.domain.actions.CheckBan
import kotlinx.coroutines.test.runTest
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerKickEvent
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

class BanRefreshActionTest {
    private val player = mock<Player>().also { whenever(it.name).thenReturn("Steve") }
    private val action = BanRefreshAction(CheckBan(), server = mock())

    private fun authorization(bans: MinecraftConnectionBansData?) = MinecraftConnectionAuthData(bans = bans, player = null)

    @Test
    fun `a player who was banned during a hot reload is kicked`() = runTest {
        action.onRefreshed(player, authorization(MinecraftConnectionBansData(uuid = apiPlayerBan(), ip = null)))

        verify(player).kick(any(), eq(PlayerKickEvent.Cause.BANNED))
    }

    @Test
    fun `a player without an active ban stays`() = runTest {
        val ended = apiPlayerBan(unbannedAt = "2024-01-02T00:00:00.000000Z")

        action.onRefreshed(player, authorization(bans = null))
        action.onRefreshed(player, authorization(MinecraftConnectionBansData(uuid = ended, ip = null)))

        verify(player, never()).kick(any(), any())
    }
}
