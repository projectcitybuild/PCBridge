package com.projectcitybuild.pcbridge.features.watchdog.domain.services

import com.projectcitybuild.pcbridge.features.watchdog.WatchDogPermissions
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.WatchdogAlert
import com.projectcitybuild.pcbridge.runtime.permissions.hasPermission
import net.kyori.adventure.text.Component
import org.bukkit.Server
import org.bukkit.entity.Player
import java.util.UUID

class OnlineStaffAlertReporter(
    private val server: Server,
    private val destination: AlertReporter,
) : AlertReporter {
    override suspend fun alert(
        player: Player,
        alert: WatchdogAlert,
    ): UUID? {
        val eventId = destination.alert(player, alert)
        val message = Component.text(alert.chatMessage)

        server.onlinePlayers
            .filter { it.hasPermission(WatchDogPermissions.CHAT_ALERTS) }
            .forEach { it.sendMessage(message) }

        return eventId
    }
}
