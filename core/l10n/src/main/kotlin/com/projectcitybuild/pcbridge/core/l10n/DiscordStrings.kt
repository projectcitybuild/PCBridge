package com.projectcitybuild.pcbridge.core.l10n

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder

class DiscordStrings internal constructor() {
    val playerJoinColor = 0x00FF00

    val playerLeaveColor = 0xFF0000

    val serverStarted = "PCBridge connected"

    val serverStopped = "PCBridge disconnected"

    fun chatMessage(
        displayName: String,
        message: String,
    ) = mm(
        "<${Hex.DYNAMIC}><displayname></${Hex.DYNAMIC}>: <${Hex.DYNAMIC}><message></${Hex.DYNAMIC}>",
        Placeholder.unparsed("displayname", displayName),
        Placeholder.unparsed("message", message),
    )

    fun playerJoined(username: String) = mm(
        "<${Hex.DYNAMIC}><username></${Hex.DYNAMIC}> joined the server",
        Placeholder.unparsed("username", username),
    )

    fun playerLeft(username: String) = mm(
        "<${Hex.DYNAMIC}><username></${Hex.DYNAMIC}> left the server",
        Placeholder.unparsed("username", username),
    )

    val discordSignEditedTitle = "Sign Edited"

    val discordBookEditedTitle = "Book Edited"

    val discordItemRenamedTitle = "Item Renamed"

    val discordLocationField = "Location"

    val discordTitleField = "Title"

    val discordBookAuthorField = "Book Author"

    val discordItemField = "Item"

    val discordItemQuantityField = "Item Quantity"

    val discordTextDiffSeparator = "---"

    fun discordTextDiff(
        oldText: String,
        newText: String,
    ) = "[OLD] $oldText\n[NEW] $newText"
}
