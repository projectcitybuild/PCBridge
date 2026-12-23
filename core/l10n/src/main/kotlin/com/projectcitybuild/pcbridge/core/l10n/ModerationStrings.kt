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

    fun playerIsOnline(name: String) = mm(
        "<${Hex.SECONDARY}><${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> is online now</${Hex.SECONDARY}>",
        Placeholder.unparsed("name", name),
    )

    fun playerLastSeen(
        name: String,
        date: String,
        age: String,
    ) = mm(
        "<${Hex.SECONDARY}><${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> was last seen " +
            "<${Hex.DYNAMIC}><age></${Hex.DYNAMIC}> ago (<${Hex.DYNAMIC}><date></${Hex.DYNAMIC}>)</${Hex.SECONDARY}>",
        Placeholder.unparsed("name", name),
        Placeholder.unparsed("date", date),
        Placeholder.unparsed("age", age),
    )

    fun playerNeverSeen(name: String) = mm(
        "<${Hex.SECONDARY}><${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> has never been seen on the server</${Hex.SECONDARY}>",
        Placeholder.unparsed("name", name),
    )

    fun errorPlayerUnknown(name: String) = mm(
        "<${Hex.ERROR}>No Minecraft account is named <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}></${Hex.ERROR}>",
        Placeholder.unparsed("name", name),
    )

    fun playerWasKicked(name: String) = mm(
        "<i><${Hex.SECONDARY}><${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> was kicked</${Hex.SECONDARY}></i>",
        Placeholder.unparsed("name", name),
    )
}
