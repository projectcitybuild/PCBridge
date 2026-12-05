package com.projectcitybuild.pcbridge.features.watchdog.domain.services

import com.projectcitybuild.pcbridge.features.watchdog.WatchDogPermissions
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.WatchdogAlert
import kotlinx.coroutines.test.runTest
import net.kyori.adventure.text.Component
import org.bukkit.Server
import org.bukkit.entity.Player
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.util.UUID

class OnlineStaffAlertReporterTest {
    @Test
    fun `notifies online players with alert permission and delegates the alert`() = runTest {
        val staff = mock<Player>()
        val otherPlayer = mock<Player>()
        whenever(staff.hasPermission(WatchDogPermissions.CHAT_ALERTS.node)).thenReturn(true)
        whenever(otherPlayer.hasPermission(WatchDogPermissions.CHAT_ALERTS.node)).thenReturn(false)
        val server = mock<Server>().also {
            whenever(it.onlinePlayers).thenReturn(setOf(staff, otherPlayer))
        }
        val delegate = mock<AlertReporter>()
        val alert = WatchdogAlert(
            type = "inventory.invalid_item",
            detector = "watchdog.invalid_item",
            title = "Invalid inventory item detected",
            description = "An invalid item was detected.",
            chatMessage = "Invalid inventory item detected for Player: 1 invalid finding.",
        )
        val eventId = UUID.randomUUID()
        whenever(delegate.alert(staff, alert)).thenReturn(eventId)
        val reporter = OnlineStaffAlertReporter(server, delegate)

        val result = reporter.alert(staff, alert)

        assertEquals(eventId, result)
        verify(delegate).alert(staff, alert)
        verify(staff).sendMessage(Component.text(alert.chatMessage))
        verify(otherPlayer, never()).sendMessage(eq(Component.text(alert.chatMessage)))
    }
}
