package com.projectcitybuild.pcbridge.features.moderate.hooks.commands

import com.projectcitybuild.pcbridge.core.datetime.services.DateTimeFormatter
import com.projectcitybuild.pcbridge.core.datetime.services.LocalizedTime
import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParserError
import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.PlayerHttpService
import com.projectcitybuild.pcbridge.features.moderate.ModeratePermissions
import com.projectcitybuild.pcbridge.features.moderate.moderateTracer
import com.projectcitybuild.pcbridge.platform.paper.commands.BrigadierCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.CommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.paper.commands.PaperCommandContext
import com.projectcitybuild.pcbridge.platform.paper.commands.PluginCommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.paper.commands.arguments.Argument
import com.projectcitybuild.pcbridge.platform.paper.commands.command
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.executesSuspending
import com.projectcitybuild.pcbridge.platform.paper.commands.requiresPermission
import com.projectcitybuild.pcbridge.platform.paper.extensions.onlinePlayer
import com.projectcitybuild.pcbridge.runtime.commands.runCommandTracedSafely
import com.projectcitybuild.pcbridge.runtime.playerlookup.PlayerLookup
import org.bukkit.Server
import org.bukkit.plugin.Plugin
import retrofit2.HttpException
import java.time.Duration
import java.time.Instant
import java.util.UUID

class SeenCommand(
    private val plugin: Plugin,
    private val server: Server,
    private val playerLookup: PlayerLookup,
    private val playerHttpService: PlayerHttpService,
    private val dateTimeFormatter: DateTimeFormatter,
    private val time: LocalizedTime,
    private val taskExecutor: CommandTaskExecutor = PluginCommandTaskExecutor(plugin),
) : BrigadierCommand {
    override val builder = command("seen") {
        description = "Shows when a player was last on the server"
        requiresPermission(ModeratePermissions.SEEN)
        argument(Argument.onlinePlayerName("player", server)) {
            executesSuspending(taskExecutor, ::execute)
        }
    }

    private suspend fun execute(context: PaperCommandContext) = context.runCommandTracedSafely(moderateTracer) {
        val name = Argument.onlinePlayerName("player", server).get(context)
        val sender = context.source.sender

        val onlinePlayer = server.onlinePlayer(name = name)
        if (onlinePlayer != null) {
            sender.sendMessage(l10n.moderation.playerIsOnline(onlinePlayer.name))
            return@runCommandTracedSafely
        }

        val uuid = findUuid(name)
        if (uuid == null) {
            sender.sendMessage(l10n.moderation.errorPlayerUnknown(name))
            return@runCommandTracedSafely
        }

        val lastSeenAt = try {
            playerHttpService.get(uuid).lastSeenAt
        } catch (_: ResponseParserError.NotFound) {
            null
        }
        if (lastSeenAt == null) {
            sender.sendMessage(l10n.moderation.playerNeverSeen(name))
            return@runCommandTracedSafely
        }

        val instant = Instant.parse(lastSeenAt)
        sender.sendMessage(
            l10n.moderation.playerLastSeen(
                name = name,
                date = dateTimeFormatter.convert(instant.epochSecond),
                age = age(instant),
            ),
        )
    }

    private suspend fun findUuid(name: String): UUID? = try {
        playerLookup.findUuid(name)
    } catch (failure: HttpException) {
        // PlayerDB sends "400 Bad Request" for a name that no account has
        if (failure.code() != 400) throw failure
        null
    }

    private fun age(instant: Instant): String {
        val age = Duration.between(instant, time.nowInstant())

        return when {
            age.toDays() > 0 -> "${age.toDays()}d"
            age.toHours() > 0 -> "${age.toHours()}h"
            age.toMinutes() > 0 -> "${age.toMinutes()}m"
            else -> "${age.seconds.coerceAtLeast(0)}s"
        }
    }
}
