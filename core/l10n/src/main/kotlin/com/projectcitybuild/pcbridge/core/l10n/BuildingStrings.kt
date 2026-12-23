package com.projectcitybuild.pcbridge.core.l10n

import net.kyori.adventure.text.TextComponent
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder

class BuildingStrings internal constructor() {
    val errorNoItemToRename = mm("<${Hex.ERROR}>No item in hand to rename</${Hex.ERROR}>")

    val nightVisionToggledOn = mm("<${Hex.SUCCESS}><i>Night vision toggled on</i></${Hex.SUCCESS}>")

    val nightVisionToggledOff = mm("<${Hex.SUCCESS}><i>Night vision toggled off</i></${Hex.SUCCESS}>")

    val receivedInvisFrame = mm("<${Hex.SUCCESS}><i>You received an invisible item frame</i></${Hex.SUCCESS}>")

    val receivedInvisFrameGlowing = mm("<${Hex.SUCCESS}><i>You received an invisible glowing frame</i></${Hex.SUCCESS}>")

    fun renamedItem(newName: TextComponent) = mm(
        "<${Hex.SECONDARY}>Renamed item in hand to <name></${Hex.SECONDARY}>",
        Placeholder.component("name", newName),
    )
}
