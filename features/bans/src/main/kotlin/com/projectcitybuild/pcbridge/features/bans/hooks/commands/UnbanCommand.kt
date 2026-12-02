package com.projectcitybuild.pcbridge.features.bans.hooks.commands

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.observability.logging.log
import com.projectcitybuild.pcbridge.core.outbox.contracts.PersistenceFailure
import com.projectcitybuild.pcbridge.features.bans.BansPermissions
import com.projectcitybuild.pcbridge.features.bans.bansTracer
import com.projectcitybuild.pcbridge.features.bans.domain.actions.UnbanUuid
import com.projectcitybuild.pcbridge.platform.paper.commands.BrigadierCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.CommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.paper.commands.PaperCommandContext
import com.projectcitybuild.pcbridge.platform.paper.commands.PluginCommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.paper.commands.arguments.Argument
import com.projectcitybuild.pcbridge.platform.paper.commands.command
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.executesSuspending
import com.projectcitybuild.pcbridge.runtime.commands.runCommandTracedSafely
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin

class UnbanCommand(
    private val plugin: Plugin,
    private val unbanUuid: UnbanUuid,
    private val taskExecutor: CommandTaskExecutor = PluginCommandTaskExecutor(plugin),
) : BrigadierCommand {
    private val playerAliasArg = Argument.string("player")

    override val builder = command("unban") {
        description = "Unbans a player from the server"
        requiresPermission(BansPermissions.MANAGE)
        argument(playerAliasArg) {
            executesSuspending(taskExecutor, ::execute)
        }
    }

    private suspend fun execute(context: PaperCommandContext) = context.runCommandTracedSafely(bansTracer) {
        val playerAlias = playerAliasArg.get(context)
        val sender = context.source.sender
        val player = sender as? Player

        try {
            unbanUuid.unban(
                playerAlias = playerAlias,
                unbannerUuid = player?.uniqueId,
                unbannerAlias = player?.name,
            )
        } catch (_: UnbanUuid.PlayerNotFound) {
            sender.sendMessage(l10n.bans.errorPlayerNotFound)
            return@runCommandTracedSafely
        } catch (_: UnbanUuid.PlayerNotBanned) {
            sender.sendMessage(l10n.bans.errorPlayerNotBanned(playerAlias))
            return@runCommandTracedSafely
        } catch (failure: PersistenceFailure) {
            log.error(failure) { "Could not persist the local unban for $playerAlias" }
            sender.sendMessage(l10n.bans.errorBanCouldNotBeSavedLocally)
            return@runCommandTracedSafely
        }

        sender.sendMessage(l10n.bans.unbanSavedLocallyRemoteSyncPending(playerAlias))
    }
}
