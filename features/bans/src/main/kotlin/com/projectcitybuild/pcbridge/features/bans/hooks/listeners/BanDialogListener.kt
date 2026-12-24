package com.projectcitybuild.pcbridge.features.bans.hooks.listeners

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.observability.logging.log
import com.projectcitybuild.pcbridge.core.observability.logging.logSync
import com.projectcitybuild.pcbridge.core.outbox.contracts.PersistenceFailure
import com.projectcitybuild.pcbridge.features.bans.BansPermissions
import com.projectcitybuild.pcbridge.features.bans.bansTracer
import com.projectcitybuild.pcbridge.features.bans.domain.actions.CreateUuidBan
import com.projectcitybuild.pcbridge.features.bans.domain.utilities.toMiniMessage
import com.projectcitybuild.pcbridge.features.bans.hooks.dialogs.CreateBanDialog
import com.projectcitybuild.pcbridge.platform.paper.extensions.onlinePlayer
import com.projectcitybuild.pcbridge.platform.paper.listeners.traced
import com.projectcitybuild.pcbridge.runtime.permissions.hasPermission
import io.papermc.paper.connection.PlayerGameConnection
import io.papermc.paper.event.player.PlayerCustomClickEvent
import org.bukkit.Server
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerKickEvent

class BanDialogListener(
    private val server: Server,
    private val createUuidBan: CreateUuidBan,
) : Listener {
    @EventHandler
    suspend fun onPlayerCustomClickEvent(event: PlayerCustomClickEvent) = event.traced(bansTracer, this::class.java) {
        if (!event.identifier.equals(CreateBanDialog.submitBanButtonKey)) return@traced

        val connection = event.commonConnection as? PlayerGameConnection
        val bannerPlayer = connection?.player ?: return@traced

        // The client sends this event, thus a player can send it without the dialog.
        if (!bannerPlayer.hasPermission(BansPermissions.MANAGE)) {
            bannerPlayer.sendMessage(l10n.errors.commandErrorNotPermitted)
            return@traced
        }

        val view = event.dialogResponseView
        if (view == null) {
            log.error { "DialogResponseView was null for ${event.identifier}" }
            return@traced
        }

        val playerName = view.getText(CreateBanDialog.PLAYER_NAME_KEY)?.trim()
        val reason = view.getText(CreateBanDialog.REASON_KEY)?.trim()
        val additionalInfo = view.getText(CreateBanDialog.ADDITIONAL_INFO_KEY)?.trim()

        logSync.info(
            "Dialog response received",
            mapOf(
                "player_name" to playerName,
                "reason" to reason,
                "additional_info" to additionalInfo,
            ),
        )

        if (playerName.isNullOrEmpty() || reason.isNullOrEmpty()) {
            val dialog = CreateBanDialog.build(
                playerName,
                reason,
                additionalInfo,
                error = if (playerName.isNullOrEmpty()) {
                    l10n.bans.errorPlayerNameCannotBeEmpty
                } else if (reason.isNullOrEmpty()) {
                    l10n.bans.errorBanReasonCannotBeEmpty
                } else {
                    null
                },
            )
            bannerPlayer.showDialog(dialog)
            return@traced
        }

        val result = try {
            createUuidBan.create(
                bannedAlias = playerName,
                bannerUuid = bannerPlayer.uniqueId,
                bannerAlias = bannerPlayer.name,
                reason = reason,
                additionalInfo = additionalInfo,
            )
        } catch (_: CreateUuidBan.PlayerNotFound) {
            bannerPlayer.sendMessage(l10n.bans.errorPlayerNotFound)
            return@traced
        } catch (_: CreateUuidBan.PlayerAlreadyBanned) {
            bannerPlayer.sendMessage(l10n.bans.errorPlayerAlreadyBanned(playerName))
            return@traced
        } catch (e: CreateUuidBan.InvalidBanInput) {
            bannerPlayer.sendMessage(l10n.errors.errorWithMessage(e.message))
            return@traced
        } catch (failure: PersistenceFailure) {
            log.error(failure) { "Could not persist the local ban for $playerName" }
            bannerPlayer.sendMessage(l10n.bans.errorBanCouldNotBeSavedLocally)
            return@traced
        }

        server.broadcast(l10n.bans.playerHasBeenBanned(playerName))

        val bannedPlayer = server.onlinePlayer(uuid = result.bannedUuid)
        bannedPlayer?.kick(
            result.ban.toMiniMessage(),
            PlayerKickEvent.Cause.BANNED,
        )
        bannerPlayer.sendMessage(l10n.bans.banSavedLocallyRemoteSyncPending(playerName))
    }
}
