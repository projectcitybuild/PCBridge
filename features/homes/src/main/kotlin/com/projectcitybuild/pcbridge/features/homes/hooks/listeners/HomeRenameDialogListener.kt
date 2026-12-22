package com.projectcitybuild.pcbridge.features.homes.hooks.listeners

import com.projectcitybuild.pcbridge.core.observability.logging.log
import com.projectcitybuild.pcbridge.core.observability.logging.logSync
import com.projectcitybuild.pcbridge.features.homes.HomesPermissions
import com.projectcitybuild.pcbridge.features.homes.domain.repositories.HomeRepository
import com.projectcitybuild.pcbridge.features.homes.homesTracer
import com.projectcitybuild.pcbridge.features.homes.hooks.dialogs.HomeRenameDialog
import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.runtime.listeners.traced
import com.projectcitybuild.pcbridge.runtime.permissions.hasPermission
import io.papermc.paper.connection.PlayerGameConnection
import io.papermc.paper.event.player.PlayerCustomClickEvent
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener

class HomeRenameDialogListener(
    private val homeRepository: HomeRepository,
) : Listener {
    @EventHandler
    suspend fun onPlayerCustomClickEvent(event: PlayerCustomClickEvent) =
        event.traced(homesTracer, this::class.java) {
            if (!event.identifier.equals(HomeRenameDialog.saveButtonKey)) return@traced

            val connection = event.commonConnection as? PlayerGameConnection
            val player = connection?.player ?: return@traced

            // The client sends this event, thus a player can send it without the dialog.
            if (!player.hasPermission(HomesPermissions.USE)) {
                player.sendMessage(l10n.errors.commandErrorNotPermitted)
                return@traced
            }

            val view = event.dialogResponseView
            if (view == null) {
                log.error { "DialogResponseView was null for ${event.identifier}" }
                return@traced
            }

            val homeId = view.getText(HomeRenameDialog.idKey)
            val newName = view.getText(HomeRenameDialog.newNameKey)?.trim()

            logSync.info(
                "Dialog response received",
                mapOf(
                    "new_name" to newName,
                    "home_id" to homeId,
                ),
            )

            if (newName.isNullOrEmpty()) {
                player.sendMessage(l10n.errors.errorNewNameCannotBeEmpty)
                return@traced
            }
            if (homeId.isNullOrEmpty()) {
                player.sendMessage(l10n.homes.errorRenameHomeNotFound)
                throw Exception("Rename failed: home id was null")
            }
            try {
                homeRepository.rename(
                    id = homeId.toInt(),
                    newName = newName,
                    player = player,
                )
                player.sendMessage(l10n.homes.homeRenamed(newName))
            } catch (e: Exception) {
                player.sendMessage(l10n.errors.errorWithMessage(e.message))
                throw e
            }
        }
}
