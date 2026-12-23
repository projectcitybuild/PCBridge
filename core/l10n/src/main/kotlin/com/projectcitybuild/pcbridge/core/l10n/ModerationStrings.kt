package com.projectcitybuild.pcbridge.core.l10n

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder

class ModerationStrings internal constructor() {
    val kickedFromServer = mm("Kicked from server.")

    fun playerWasKickedForReason(
        name: String,
        reason: String,
    ) = mm(
        "<i><${Hex.SECONDARY}><${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> was kicked: " +
            "<${Hex.DYNAMIC}><reason></${Hex.DYNAMIC}></${Hex.SECONDARY}></i>",
        Placeholder.unparsed("name", name),
        Placeholder.unparsed("reason", reason),
    )

    fun playerWasKicked(name: String) = mm(
        "<i><${Hex.SECONDARY}><${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> was kicked</${Hex.SECONDARY}></i>",
        Placeholder.unparsed("name", name),
    )
}
