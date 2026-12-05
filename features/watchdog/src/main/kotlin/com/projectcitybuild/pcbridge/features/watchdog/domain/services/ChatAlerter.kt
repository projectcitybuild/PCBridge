package com.projectcitybuild.pcbridge.features.watchdog.domain.services

import com.projectcitybuild.pcbridge.core.localconfig.Environment
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.WatchdogAlert
import net.kyori.adventure.text.Component
import org.bukkit.Server
import org.bukkit.entity.Player
import java.util.UUID

class ChatAlerter(
    private val server: Server,
    environment: Environment,
) : AlertReporter {
    init {
        check(environment.isE2e) {
            "Chat alerts are only available in the E2E environment"
        }
    }

    override suspend fun alert(
        player: Player,
        alert: WatchdogAlert,
    ): UUID? {
        server.broadcast(Component.text("[E2E] ${alert.chatMessage}"))
        return null
    }
}
