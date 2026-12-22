package com.projectcitybuild.pcbridge.features.pim.domain.repositories

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftOpAuditStoreRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.OpElevateHttpService
import org.bukkit.Server

class OpAuditRepository(
    private val server: Server,
    private val opElevateHttpService: OpElevateHttpService,
) {
    suspend fun auditCommand(
        command: String,
        actor: Actor,
    ) {
        opElevateHttpService.audit(
            command = command,
            actor = actor.type,
            ip = server.ip(),
            meta = actor.meta,
        )
    }

    sealed class Actor(val type: MinecraftOpAuditStoreRequest.Actor, val meta: String? = null) {
        object Rcon : Actor(
            type = MinecraftOpAuditStoreRequest.Actor.rcon,
        )

        object Console : Actor(
            type = MinecraftOpAuditStoreRequest.Actor.console,
        )

        data class CommandBlock(val blockMeta: String?) : Actor(
            type = MinecraftOpAuditStoreRequest.Actor.command_block,
            meta = blockMeta,
        )

        object Unknown : Actor(
            type = MinecraftOpAuditStoreRequest.Actor.unknown,
        )
    }
}

private fun Server.ip(): String {
    if (ip.isEmpty()) return "127.0.0.1"
    return ip
}
