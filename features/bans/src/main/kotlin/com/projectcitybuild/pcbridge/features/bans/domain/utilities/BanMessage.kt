package com.projectcitybuild.pcbridge.features.bans.domain.utilities

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.GameIPBan
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerBanData
import com.projectcitybuild.pcbridge.features.bans.domain.data.LocalBan
import net.kyori.adventure.text.minimessage.MiniMessage
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

fun MinecraftPlayerBanData.toMiniMessage() = l10n.bans.playerBanMessage(
    reason?.let { MiniMessage.miniMessage().deserialize(it) },
    // The message shows the UTC date and time without an offset.
    expiresAt?.let { LocalDateTime.parse(it, DateTimeFormatter.ISO_DATE_TIME).toString() },
)

fun LocalBan.toMiniMessage() = l10n.bans.playerBanMessage(
    MiniMessage.miniMessage().deserialize(reason),
    expiresAt?.atZone(ZoneOffset.UTC)?.toLocalDateTime()?.toString(),
)

fun GameIPBan.toMiniMessage() = l10n.bans.ipBanMessage(MiniMessage.miniMessage().deserialize(reason))
