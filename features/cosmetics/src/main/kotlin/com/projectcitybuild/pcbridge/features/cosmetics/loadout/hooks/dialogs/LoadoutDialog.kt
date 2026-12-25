package com.projectcitybuild.pcbridge.features.cosmetics.loadout.hooks.dialogs

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.features.cosmetics.catalogue.Cosmetic
import com.projectcitybuild.pcbridge.features.cosmetics.catalogue.CosmeticCatalogue
import com.projectcitybuild.pcbridge.features.cosmetics.catalogue.CosmeticSlot
import com.projectcitybuild.pcbridge.features.cosmetics.loadout.Loadouts
import com.projectcitybuild.pcbridge.features.cosmetics.settings.CosmeticSettings
import io.papermc.paper.dialog.Dialog
import io.papermc.paper.registry.data.dialog.ActionButton
import io.papermc.paper.registry.data.dialog.DialogBase
import io.papermc.paper.registry.data.dialog.action.DialogAction
import io.papermc.paper.registry.data.dialog.body.DialogBody
import io.papermc.paper.registry.data.dialog.type.DialogType
import net.kyori.adventure.text.Component
import org.bukkit.entity.Player

/**
 * The menu to browse and wear cosmetics. Shows all the slots, but only the
 * cosmetics that the player owns.
 */
class LoadoutDialog(
    private val catalogue: CosmeticCatalogue,
    private val loadouts: Loadouts,
    private val settings: CosmeticSettings,
) {
    fun showHome(player: Player) {
        val uuid = player.uniqueId
        val ownedSlots = loadouts.owned(uuid).map { it.slot }.toSet()
        val showsOthers = settings.showsOthers(uuid)

        val slotButtons = catalogue.slots.map { slot ->
            if (slot !in ownedSlots) return@map emptySlotButton(slot)

            val worn = loadouts.wornCosmetic(uuid, slot)
            button(
                label = if (worn == null) {
                    l10n.loadout.slotButton(slot.displayName)
                } else {
                    l10n.loadout.slotButtonWorn(slot.displayName, worn.displayName)
                },
                action = LoadoutAction.OpenSlot(slot.name),
            )
        }
        val othersButton = button(
            label = l10n.loadout.othersButton(showsOthers),
            hover = l10n.loadout.othersButtonHover,
            action = LoadoutAction.ShowOthers(!showsOthers),
        )
        show(
            player = player,
            title = l10n.loadout.title,
            body = if (ownedSlots.isEmpty()) l10n.loadout.nothingOwned else l10n.loadout.description,
            buttons = slotButtons + othersButton,
            exit = button(l10n.loadout.closeButton),
        )
    }

    fun showSlot(
        player: Player,
        slot: CosmeticSlot<*>,
    ) {
        val uuid = player.uniqueId
        val worn = loadouts.wornCosmetic(uuid, slot)
        val owned = loadouts.owned(uuid).filter { it.slot === slot }
        if (owned.isEmpty()) return showHome(player)

        val removeButton = button(l10n.loadout.removeButton, action = LoadoutAction.Unequip(slot.name))
        show(
            player = player,
            title = l10n.loadout.slotButton(slot.displayName),
            body = l10n.loadout.description,
            buttons = owned.map { cosmeticButton(it, isWorn = it === worn) } + listOfNotNull(removeButton.takeIf { worn != null }),
            exit = button(l10n.loadout.backButton, action = LoadoutAction.OpenHome),
        )
    }

    /**
     * The client cannot disable a button, and a button without an action closes the
     * menu. Thus this button opens the same menu again.
     */
    private fun emptySlotButton(slot: CosmeticSlot<*>) = button(
        label = l10n.loadout.slotButtonNoneOwned(slot.displayName),
        action = LoadoutAction.OpenHome,
    )

    private fun cosmeticButton(
        cosmetic: Cosmetic<*>,
        isWorn: Boolean,
    ) = button(
        label = if (isWorn) {
            l10n.loadout.cosmeticButtonWorn(cosmetic.displayName)
        } else {
            l10n.loadout.cosmeticButton(cosmetic.displayName)
        },
        hover = cosmetic.preview,
        action = LoadoutAction.Equip(cosmetic.id),
    )

    private fun button(
        label: Component,
        hover: Component? = null,
        action: LoadoutAction? = null,
    ) = ActionButton.create(
        label,
        hover,
        BUTTON_WIDTH,
        action?.let { DialogAction.customClick(it.toKey(), null) },
    )

    private fun show(
        player: Player,
        title: Component,
        body: Component,
        buttons: List<ActionButton>,
        exit: ActionButton,
    ) = player.showDialog(
        Dialog.create { builder ->
            builder.empty()
                .base(
                    DialogBase.builder(title)
                        .afterAction(DialogBase.DialogAfterAction.CLOSE)
                        .body(listOf(DialogBody.plainMessage(body)))
                        .build(),
                )
                .type(DialogType.multiAction(buttons, exit, COLUMNS))
        },
    )

    private companion object {
        const val BUTTON_WIDTH = 180
        const val COLUMNS = 2
    }
}
