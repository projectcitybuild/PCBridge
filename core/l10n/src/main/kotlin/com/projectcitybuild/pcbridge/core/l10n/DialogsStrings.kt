package com.projectcitybuild.pcbridge.core.l10n

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder

class DialogsStrings internal constructor() {
    fun currentResourceName(name: String) = mm(
        "Current name: <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}>",
        Placeholder.unparsed("name", name),
    )

    val newNameInputLabel = requiredField("New Name")

    val dialogSaveButton = Component.text("Save")

    val dialogCancelButton = Component.text("Cancel")

    val dialogCancelButtonGray = Component.text("Cancel", secondaryColor)

    val discardDialogInputHover = Component.text("Click to discard your input")
}
