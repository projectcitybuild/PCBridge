package com.projectcitybuild.pcbridge.core.l10n

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.format.TextDecoration

class WarningsStrings internal constructor() {
    val warningCreationInstructions =
        mm(
            "<${Hex.SECONDARY}>Click the link below to create a warning for this player</${Hex.SECONDARY}>",
        )

    fun warningCreationLink(url: String) = Component
        .text(url, dynamicColor)
        .decorate(TextDecoration.UNDERLINED)
        .clickEvent(ClickEvent.openUrl(url))
}
