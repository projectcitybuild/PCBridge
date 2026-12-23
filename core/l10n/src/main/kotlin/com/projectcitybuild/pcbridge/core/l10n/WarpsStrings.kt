package com.projectcitybuild.pcbridge.core.l10n

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder

class WarpsStrings internal constructor() {
    val warpsListTitle = "Warps"

    fun warpListItem(
        name: String,
        world: String,
    ) = mm(
        "<${Hex.SECONDARY}>\"<${Hex.DYNAMIC}><u><name></u></${Hex.DYNAMIC}>\" " +
            "(<${Hex.DYNAMIC}><world></${Hex.DYNAMIC}>)</${Hex.SECONDARY}>",
        Placeholder.unparsed("name", name),
        Placeholder.unparsed("world", world),
    )

    val errorRenameWarpNotFound = mm("<${Hex.ERROR}>Error: Warp not found</${Hex.ERROR}>")

    val renameWarpDialogTitle = Component.text("Rename Warp")

    val warpIdInputLabel = Component.text("Warp ID")

    val renameWarpButtonHover = Component.text("Click to rename the warp")

    fun errorWarpNotFound(name: String) = mm(
        "<${Hex.ERROR}>Could not find warp <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}></${Hex.ERROR}>",
        Placeholder.unparsed("name", name),
    )

    fun warpCreated(name: String) = mm(
        "<${Hex.SUCCESS}><${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> created</${Hex.SUCCESS}>",
        Placeholder.unparsed("name", name),
    )

    fun warpDeleted(name: String) = mm(
        "<${Hex.SUCCESS}><${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> deleted</${Hex.SUCCESS}>",
        Placeholder.unparsed("name", name),
    )

    fun warpMoved(name: String) = mm(
        "<${Hex.SUCCESS}><${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> moved to your location</${Hex.SUCCESS}>",
        Placeholder.unparsed("name", name),
    )

    fun warpRenamed(newName: String) = mm(
        "<${Hex.SUCCESS}>Warp renamed to <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}></${Hex.SUCCESS}>",
        Placeholder.unparsed("name", newName),
    )

    val noWarpsFound = mm("<${Hex.SECONDARY}>No warps found</${Hex.SECONDARY}>")
}
