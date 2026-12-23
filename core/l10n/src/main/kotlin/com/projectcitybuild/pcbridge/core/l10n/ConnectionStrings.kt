package com.projectcitybuild.pcbridge.core.l10n

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder

class ConnectionStrings internal constructor() {
    fun flaggedPlayerJoined(name: String) = mm(
        "<${Hex.WARNING}>Flagged player <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> joined the server</${Hex.WARNING}>",
        Placeholder.unparsed("name", name),
    )

    val errorUnableToAuthConnection =
        Component.text("Unable to authorize your connection. Please try again later.", errorColor)
}
