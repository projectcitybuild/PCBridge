package com.projectcitybuild.pcbridge.core.l10n

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder

class LoadoutStrings internal constructor() {
    val title = Component.text("Loadout")

    val description = mm(
        "<${Hex.SECONDARY}>Choose how you look to other players</${Hex.SECONDARY}>",
    )

    val nothingOwned = mm(
        "<${Hex.SECONDARY}>You do not own cosmetics</${Hex.SECONDARY}>",
    )

    fun slotButton(slot: String) = mm(
        "<${Hex.DYNAMIC}><slot></${Hex.DYNAMIC}>",
        Placeholder.unparsed("slot", slot),
    )

    fun slotButtonWorn(
        slot: String,
        cosmetic: String,
    ) = mm(
        "<${Hex.DYNAMIC}><slot></${Hex.DYNAMIC}>: <${Hex.DYNAMIC}><cosmetic></${Hex.DYNAMIC}>",
        Placeholder.unparsed("slot", slot),
        Placeholder.unparsed("cosmetic", cosmetic),
    )

    fun slotButtonNoneOwned(slot: String) = mm(
        "<${Hex.SECONDARY}><${Hex.DYNAMIC}><slot></${Hex.DYNAMIC}>: None owned</${Hex.SECONDARY}>",
        Placeholder.unparsed("slot", slot),
    )

    fun cosmeticButton(cosmetic: String) = mm(
        "<${Hex.DYNAMIC}><cosmetic></${Hex.DYNAMIC}>",
        Placeholder.unparsed("cosmetic", cosmetic),
    )

    fun cosmeticButtonWorn(cosmetic: String) = mm(
        "<${Hex.SUCCESS}>✔ <${Hex.DYNAMIC}><cosmetic></${Hex.DYNAMIC}></${Hex.SUCCESS}>",
        Placeholder.unparsed("cosmetic", cosmetic),
    )

    val removeButton = Component.text("Remove", warningColor)

    val backButton = Component.text("Back", secondaryColor)

    val closeButton = Component.text("Close", secondaryColor)

    fun othersButton(isShown: Boolean) = mm(
        "Effects of other players: <${Hex.DYNAMIC}><state></${Hex.DYNAMIC}>",
        Placeholder.unparsed("state", isShown.onOff()),
    )

    val othersButtonHover = Component.text("Particles, pets, wearables and photo poses")

    val errorNotOwned = mm(
        "<${Hex.ERROR}>You do not own that cosmetic</${Hex.ERROR}>",
    )

    val errorDataUnavailable = mm(
        "<${Hex.ERROR}>Your cosmetics are not available now. Connect again to try again</${Hex.ERROR}>",
    )
}
