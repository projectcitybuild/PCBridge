package com.projectcitybuild.pcbridge.features.audit.commands.hooks

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.CommandActorType
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.CommandExecutionOutcome
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftCommandExecutionAuditStoreRequestEventsInner
import com.projectcitybuild.pcbridge.features.audit.domain.services.CommandExecutionAuditService
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import org.bukkit.command.BlockCommandSender
import org.bukkit.command.CommandSender
import org.bukkit.command.ConsoleCommandSender
import org.bukkit.command.RemoteConsoleCommandSender
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerCommandPreprocessEvent
import org.bukkit.event.server.ServerCommandEvent
import java.time.Instant
import java.util.Locale
import java.util.UUID

class CommandExecutionAuditListener(
    private val session: SessionStore,
    private val auditService: CommandExecutionAuditService,
    private val commandBlockSuppression: CommandBlockAuditSuppression =
        CommandBlockAuditSuppression(),
) : Listener {
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    suspend fun onPlayerCommand(event: PlayerCommandPreprocessEvent) {
        audit(event.player, event.message)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    suspend fun onServerCommand(event: ServerCommandEvent) {
        audit(event.sender, event.command)
    }

    private suspend fun audit(
        sender: CommandSender,
        input: String,
    ) {
        val now = Instant.now()
        val command = sanitizeCommandInput(input) ?: return

        if (sender is BlockCommandSender) {
            val block = sender.block
            if (!commandBlockSuppression.shouldAudit(
                    worldUUID = block.world.uid,
                    x = block.x,
                    y = block.y,
                    z = block.z,
                    command = command,
                )
            ) {
                return
            }
        }

        val player = sender as? Player
        val location = when (sender) {
            is Entity -> sender.location
            is BlockCommandSender -> sender.block.location
            else -> null
        }
        val elevationId = player?.let {
            session.state.players[it.uniqueId]
                ?.syncedValue
                ?.opElevation
                ?.takeIf { elevation -> elevation.isActiveAt(now) }
                ?.id
        }
        auditService.record(
            MinecraftCommandExecutionAuditStoreRequestEventsInner(
                id = UUID.randomUUID(),
                playerUuid = player?.uniqueId?.toString(),
                elevationId = elevationId,
                worldUuid = location?.world?.uid,
                actorType = sender.actorType(),
                commandRoot = command.root,
                commandInput = command.input,
                x = location?.x,
                y = location?.y,
                z = location?.z,
                pitch = location?.pitch?.toDouble(),
                yaw = location?.yaw?.toDouble(),
                wasOp = sender.isOp,
                outcome = CommandExecutionOutcome.unknown,
                createdAt = now.toString(),
            ),
        )
    }

    private fun CommandSender.actorType() = when (this) {
        is Player -> CommandActorType.player
        is RemoteConsoleCommandSender -> CommandActorType.rcon
        is ConsoleCommandSender -> CommandActorType.console
        is BlockCommandSender -> CommandActorType.command_block
        else -> CommandActorType.unknown
    }
}

internal data class SanitizedCommand(
    val root: String,
    val input: String,
    val wasRedacted: Boolean = false,
)

internal fun sanitizeCommandInput(command: String): SanitizedCommand? {
    val normalized = command.trim().removePrefix("/").trim()
    val root = normalized
        .split(Regex("\\s+"), limit = 2)
        .first()
        .substringAfterLast(':')
        .lowercase(Locale.ROOT)
        .takeIf(String::isNotBlank) ?: return null
    val commandRootIsSensitive = root in SENSITIVE_ARGUMENT_COMMANDS
    val safeInput = if (commandRootIsSensitive) {
        "$root <redacted>"
    } else {
        SENSITIVE_ARGUMENT_PATTERN.replace(normalized) { match ->
            "${match.groupValues[1]}<redacted>"
        }
    }
    return SanitizedCommand(
        root = root,
        input = safeInput,
        wasRedacted = commandRootIsSensitive || SENSITIVE_ARGUMENT_PATTERN.containsMatchIn(normalized),
    )
}

private val SENSITIVE_ARGUMENT_COMMANDS = setOf(
    "code",
    "login",
    "password",
    "register",
    "token",
    "a",
    // Player messaging commands from Essentials
    "whisper",
    "w",
    "reply",
    "r",
    "msg",
    "m",
    "tell",
    "t",
    "pm",
)

private val SENSITIVE_ARGUMENT_PATTERN = Regex(
    """(?i)((?:--?)?(?:password|passwd|token|secret|code|pin|api[_-]?key)\s*[=:\s]\s*)("[^"]*"|'[^']*'|\S+)""",
)
