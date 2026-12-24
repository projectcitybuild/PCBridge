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

    val errorOwnInventory = mm("<${Hex.ERROR}>Open your own inventory with your inventory key</${Hex.ERROR}>")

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

    val youWereMuted = mm("<${Hex.ERROR}>You have been muted</${Hex.ERROR}>")

    val youWereUnmuted = mm("<${Hex.SUCCESS}>You are no longer muted</${Hex.SUCCESS}>")

    val errorYouAreMuted = mm("<${Hex.ERROR}>You are muted, thus your message was not sent</${Hex.ERROR}>")

    fun playerMuted(name: String) = mm(
        "<${Hex.SUCCESS}><${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> is now muted</${Hex.SUCCESS}>",
        Placeholder.unparsed("name", name),
    )

    fun playerUnmuted(name: String) = mm(
        "<${Hex.SUCCESS}><${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> is no longer muted</${Hex.SUCCESS}>",
        Placeholder.unparsed("name", name),
    )

    fun errorPlayerUnknown(name: String) = mm(
        "<${Hex.ERROR}>No Minecraft account is named <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}></${Hex.ERROR}>",
        Placeholder.unparsed("name", name),
    )

    fun errorPlayerNeverJoined(name: String) = mm(
        "<${Hex.ERROR}><${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> has never joined the server</${Hex.ERROR}>",
        Placeholder.unparsed("name", name),
    )

    fun playerWasKicked(name: String) = mm(
        "<i><${Hex.SECONDARY}><${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> was kicked</${Hex.SECONDARY}></i>",
        Placeholder.unparsed("name", name),
    )
}
