package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.GameIPBan
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionPlayerData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerBanData

val MinecraftConnectionPlayerData.isStaff: Boolean
    get() = roles.any { it.roleType?.lowercase() == "staff" }

val MinecraftPlayerBanData.isActive: Boolean
    get() = unbannedAt == null

val GameIPBan.isActive: Boolean
    get() = unbannedAt == null
