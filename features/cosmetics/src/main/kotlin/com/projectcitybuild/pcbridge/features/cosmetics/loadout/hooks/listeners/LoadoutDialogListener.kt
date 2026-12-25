package com.projectcitybuild.pcbridge.features.cosmetics.loadout.hooks.listeners

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.features.cosmetics.catalogue.CosmeticCatalogue
import com.projectcitybuild.pcbridge.features.cosmetics.cosmeticsTracer
import com.projectcitybuild.pcbridge.features.cosmetics.loadout.EquipResult
import com.projectcitybuild.pcbridge.features.cosmetics.loadout.LoadoutPermissions
import com.projectcitybuild.pcbridge.features.cosmetics.loadout.Loadouts
import com.projectcitybuild.pcbridge.features.cosmetics.loadout.hooks.dialogs.LoadoutAction
import com.projectcitybuild.pcbridge.features.cosmetics.loadout.hooks.dialogs.LoadoutDialog
import com.projectcitybuild.pcbridge.features.cosmetics.settings.CosmeticSettings
import com.projectcitybuild.pcbridge.platform.paper.listeners.traced
import com.projectcitybuild.pcbridge.runtime.permissions.hasPermission
import io.papermc.paper.connection.PlayerGameConnection
import io.papermc.paper.event.player.PlayerCustomClickEvent
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener

class LoadoutDialogListener(
    private val catalogue: CosmeticCatalogue,
    private val loadouts: Loadouts,
    private val settings: CosmeticSettings,
    private val dialog: LoadoutDialog,
) : Listener {
    @EventHandler
    suspend fun onPlayerCustomClickEvent(event: PlayerCustomClickEvent) = event.traced(cosmeticsTracer, this::class.java) {
        val action = LoadoutAction.fromKey(event.identifier) ?: return@traced
        val connection = event.commonConnection as? PlayerGameConnection
        val player = connection?.player ?: return@traced

        // The client sends this event, thus a player can send it without the dialog.
        if (!player.hasPermission(LoadoutPermissions.USE)) {
            player.sendMessage(l10n.errors.commandErrorNotPermitted)
            return@traced
        }
        when (action) {
            is LoadoutAction.OpenHome -> dialog.showHome(player)
            is LoadoutAction.OpenSlot -> catalogue.findSlot(action.slot)?.let { dialog.showSlot(player, it) }
            is LoadoutAction.Equip -> equip(player, action.cosmeticId)
            is LoadoutAction.Unequip -> catalogue.findSlot(action.slot)?.let { slot ->
                loadouts.unequip(player.uniqueId, slot)
                dialog.showSlot(player, slot)
            }
            is LoadoutAction.ShowOthers -> {
                settings.setShowsOthers(player.uniqueId, action.isShown)
                dialog.showHome(player)
            }
        }
    }

    private suspend fun equip(
        player: Player,
        cosmeticId: String,
    ) = when (loadouts.equip(player.uniqueId, cosmeticId)) {
        EquipResult.EQUIPPED -> catalogue.find(cosmeticId)?.let { dialog.showSlot(player, it.slot) } ?: Unit
        // Do not tell which IDs exist.
        EquipResult.NOT_OWNED, EquipResult.UNKNOWN_COSMETIC -> player.sendMessage(l10n.loadout.errorNotOwned)
        EquipResult.PLAYER_DATA_UNAVAILABLE -> player.sendMessage(l10n.loadout.errorDataUnavailable)
    }
}
