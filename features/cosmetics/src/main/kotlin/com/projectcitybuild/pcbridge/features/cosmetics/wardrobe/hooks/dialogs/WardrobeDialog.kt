package com.projectcitybuild.pcbridge.features.cosmetics.wardrobe.hooks.dialogs

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.features.cosmetics.catalogue.Cosmetic
import com.projectcitybuild.pcbridge.features.cosmetics.catalogue.CosmeticCatalogue
import com.projectcitybuild.pcbridge.features.cosmetics.catalogue.CosmeticSlot
import com.projectcitybuild.pcbridge.features.cosmetics.settings.CosmeticSettings
import com.projectcitybuild.pcbridge.features.cosmetics.wardrobe.Wardrobe
import io.papermc.paper.dialog.Dialog
import io.papermc.paper.registry.data.dialog.ActionButton
import io.papermc.paper.registry.data.dialog.DialogBase
import io.papermc.paper.registry.data.dialog.action.DialogAction
import io.papermc.paper.registry.data.dialog.body.DialogBody
import io.papermc.paper.registry.data.dialog.type.DialogType
import net.kyori.adventure.text.Component
import org.bukkit.entity.Player

/**
 * The menu to browse and wear cosmetics. Shows only the cosmetics that the player
 * owns.
 */
class WardrobeDialog(
    private val catalogue: CosmeticCatalogue,
    private val wardrobe: Wardrobe,
    private val settings: CosmeticSettings,
) {
    fun showHome(player: Player) {
        val uuid = player.uniqueId
        val ownedSlots = wardrobe.owned(uuid).map { it.slot }.toSet()
        val showsOthers = settings.showsOthers(uuid)

        val slotButtons = catalogue.slots.filter { it in ownedSlots }.map { slot ->
            val worn = wardrobe.wornCosmetic(uuid, slot)
            button(
                label = if (worn == null) {
                    l10n.wardrobe.slotButton(slot.displayName)
                } else {
                    l10n.wardrobe.slotButtonWorn(slot.displayName, worn.displayName)
                },
                action = WardrobeAction.OpenSlot(slot.name),
            )
        }
        val othersButton = button(
            label = l10n.wardrobe.othersButton(showsOthers),
            hover = l10n.wardrobe.othersButtonHover,
            action = WardrobeAction.ShowOthers(!showsOthers),
        )
        show(
            player = player,
            title = l10n.wardrobe.title,
            body = if (slotButtons.isEmpty()) l10n.wardrobe.nothingOwned else l10n.wardrobe.description,
            buttons = slotButtons + othersButton,
            exit = button(l10n.wardrobe.closeButton),
        )
    }

    fun showSlot(
        player: Player,
        slot: CosmeticSlot<*>,
    ) {
        val uuid = player.uniqueId
        val worn = wardrobe.wornCosmetic(uuid, slot)
        val owned = wardrobe.owned(uuid).filter { it.slot === slot }
        if (owned.isEmpty()) return showHome(player)

        val removeButton = button(l10n.wardrobe.removeButton, action = WardrobeAction.Unequip(slot.name))
        show(
            player = player,
            title = l10n.wardrobe.slotButton(slot.displayName),
            body = l10n.wardrobe.description,
            buttons = owned.map { cosmeticButton(it, isWorn = it === worn) } + listOfNotNull(removeButton.takeIf { worn != null }),
            exit = button(l10n.wardrobe.backButton, action = WardrobeAction.OpenHome),
        )
    }

    private fun cosmeticButton(
        cosmetic: Cosmetic<*>,
        isWorn: Boolean,
    ) = button(
        label = if (isWorn) {
            l10n.wardrobe.cosmeticButtonWorn(cosmetic.displayName)
        } else {
            l10n.wardrobe.cosmeticButton(cosmetic.displayName)
        },
        hover = cosmetic.preview,
        action = WardrobeAction.Equip(cosmetic.id),
    )

    private fun button(
        label: Component,
        hover: Component? = null,
        action: WardrobeAction? = null,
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
