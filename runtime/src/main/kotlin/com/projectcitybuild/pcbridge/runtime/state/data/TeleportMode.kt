package com.projectcitybuild.pcbridge.runtime.state.data

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.TeleportMode as ApiTeleportMode

/**
 * Tells what happens when a different player teleports to this player.
 */
enum class TeleportMode {
    /** This player must accept a request before the teleport. */
    REQUEST,

    /** The teleport occurs immediately. */
    AUTO,

    /** The teleport is refused. */
    OFF,
}

/**
 * The parser gives null for a mode that this version does not know. Such a
 * player must accept a request, because their consent is not known.
 */
fun ApiTeleportMode?.toDomain() = when (this) {
    ApiTeleportMode.auto -> TeleportMode.AUTO
    ApiTeleportMode.off -> TeleportMode.OFF
    ApiTeleportMode.request, null -> TeleportMode.REQUEST
}

fun TeleportMode.toApi() = when (this) {
    TeleportMode.REQUEST -> ApiTeleportMode.request
    TeleportMode.AUTO -> ApiTeleportMode.auto
    TeleportMode.OFF -> ApiTeleportMode.off
}
