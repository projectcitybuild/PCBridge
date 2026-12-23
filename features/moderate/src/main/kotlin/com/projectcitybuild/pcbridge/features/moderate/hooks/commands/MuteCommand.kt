package com.projectcitybuild.pcbridge.features.moderate.hooks.commands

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
import com.projectcitybuild.pcbridge.platform.paper.extensions.onlinePlayer
import com.projectcitybuild.pcbridge.runtime.commands.runCommandTracedSafely
import com.projectcitybuild.pcbridge.runtime.playerlookup.PlayerLookup
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import org.bukkit.Server
import org.bukkit.plugin.Plugin
import retrofit2.HttpException
import java.util.UUID

/**
 * The /mute command, or the /unmute command if [muted] is false.
 */
class MuteCommand(
    private val muted: Boolean,
    private val plugin: Plugin,
    private val server: Server,
    private val playerLookup: PlayerLookup,
    private val playerHttpService: PlayerHttpService,
    private val session: SessionStore,
    private val taskExecutor: CommandTaskExecutor = PluginCommandTaskExecutor(plugin),
) : BrigadierCommand {
    override val builder = command(if (muted) "mute" else "unmute") {
        description = if (muted) "Stops a player from sending messages" else "Lets a player send messages again"
        requiresPermission(ModeratePermissions.MUTE)
        argument(Argument.onlinePlayerName("player", server)) {
            executesSuspending(taskExecutor, ::execute)
        }
    }

    private suspend fun execute(context: PaperCommandContext) = context.runCommandTracedSafely(moderateTracer) {
        val name = Argument.onlinePlayerName("player", server).get(context)
        val sender = context.source.sender

        val uuid = findUuid(name)
        if (uuid == null) {
            sender.sendMessage(l10n.moderation.errorPlayerUnknown(name))
            return@runCommandTracedSafely
        }
        try {
            playerHttpService.setMuted(uuid, muted)
        } catch (_: ResponseParserError.NotFound) {
            sender.sendMessage(l10n.moderation.errorPlayerNeverJoined(name))
            return@runCommandTracedSafely
        }
        updateSession(uuid)

        sender.sendMessage(
            if (muted) l10n.moderation.playerMuted(name) else l10n.moderation.playerUnmuted(name),
        )
        server.onlinePlayer(uuid = uuid)?.sendMessage(
            if (muted) l10n.moderation.youWereMuted else l10n.moderation.youWereUnmuted,
        )
    }

    private suspend fun updateSession(uuid: UUID) = session.mutate { state ->
        val current = state.players[uuid]
        val synced = current?.syncedValue
        val profile = synced?.player
        if (profile == null) {
            // A player without synced data gets the value from the next sync
            state
        } else {
            val next = current.copy(synced = synced.copy(player = profile.copy(muted = muted)))
            state.copy(players = state.players + (uuid to next))
        }
    }

    private suspend fun findUuid(name: String): UUID? = try {
        playerLookup.findUuid(name)
    } catch (failure: HttpException) {
        // PlayerDB sends "400 Bad Request" for a name that no account has
        if (failure.code() != 400) throw failure
        null
    }
}
