package com.projectcitybuild.pcbridge.platform.webserver.data

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.RemoteConfigVersion
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.GameIPBan
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MailCategory
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayer
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerBanData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftWarpNameIndex200ResponseInner
import java.util.UUID

sealed class WebhookEvent {
    data class PlayerSyncRequested(
        val playerUUID: UUID,
    ): WebhookEvent()

    data class UUIDBanRequested(
        val ban: MinecraftPlayerBanData,
        val bannedPlayer: MinecraftPlayer?,
    ): WebhookEvent()

    data class IPBanRequested(
        val ban: GameIPBan,
    ): WebhookEvent()

    data class SyncWarps(
        val warpNames: List<MinecraftWarpNameIndex200ResponseInner>,
    ): WebhookEvent()

    data class SyncRemoteConfig(
        val config: RemoteConfigVersion,
    ): WebhookEvent()

    data class PlayerMailReceived(
        val playerUUIDs: List<UUID>,
        val category: MailCategory,
        val senderName: String,
    ): WebhookEvent() {
        // Webhooks are logged. Log the count, not every UUID of a large announcement.
        override fun toString() = "PlayerMailReceived(players=${playerUUIDs.size}, category=$category, senderName=$senderName)"
    }
}
