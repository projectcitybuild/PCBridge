package com.projectcitybuild.pcbridge.core.l10n

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.event.HoverEvent
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder

class BansStrings internal constructor() {
    val errorPlayerNameCannotBeEmpty =
        mm("<${Hex.ERROR}>Error: Player name cannot be empty</${Hex.ERROR}>")

    val errorBanReasonCannotBeEmpty =
        mm("<${Hex.ERROR}>Error: Reason cannot be empty</${Hex.ERROR}>")

    val errorPlayerNotFound =
        mm("<${Hex.ERROR}>Error: Player not found</${Hex.ERROR}>")

    fun errorPlayerNotBanned(name: String) = mm(
        "<${Hex.ERROR}>Error: <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> is not locally banned</${Hex.ERROR}>",
        Placeholder.unparsed("name", name),
    )

    fun errorPlayerAlreadyBanned(name: String) = mm(
        "<${Hex.ERROR}>Error: <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> is already banned</${Hex.ERROR}>",
        Placeholder.unparsed("name", name),
    )

    val errorBanCouldNotBeSavedLocally =
        mm("<${Hex.ERROR}>Error: The ban could not be saved locally</${Hex.ERROR}>")

    fun banSavedLocallyRemoteSyncPending(name: String) = mm(
        "<${Hex.SUCCESS}>Ban for <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> was saved locally; " +
            "remote synchronization is pending.</${Hex.SUCCESS}>",
        Placeholder.unparsed("name", name),
    )

    fun unbanSavedLocallyRemoteSyncPending(name: String) = mm(
        "<${Hex.SUCCESS}>Ban for <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> was removed locally; " +
            "remote synchronization is pending.</${Hex.SUCCESS}>",
        Placeholder.unparsed("name", name),
    )

    fun playerBannedAnnouncement(name: String) = mm(
        "<${Hex.SECONDARY}><${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> has been banned</${Hex.SECONDARY}>",
        Placeholder.unparsed("name", name),
    )

    fun playerBanMessage(
        reason: Component?,
        expiresAt: String?,
    ) = mm(
        """
        <${Hex.ERROR}><b>This account is banned.</b></${Hex.ERROR}>

        <${Hex.SECONDARY}>Reason:</${Hex.SECONDARY}> <reason>
        <${Hex.SECONDARY}>Expires:</${Hex.SECONDARY}> <${Hex.DYNAMIC}><expires></${Hex.DYNAMIC}>

        <${Hex.LINK}>Appeal @ https://projectcitybuild.com</${Hex.LINK}>
        """.trimIndent(),
        Placeholder.component("reason", reason ?: Component.text("No reason provided")),
        Placeholder.unparsed("expires", expiresAt ?: "Never"),
    )

    fun ipBanMessage(reason: Component?) = mm(
        """
        <${Hex.ERROR}><b>This IP address is banned.</b></${Hex.ERROR}>

        <${Hex.SECONDARY}>Reason:</${Hex.SECONDARY}> <reason>

        <${Hex.LINK}>Appeal @ https://projectcitybuild.com</${Hex.LINK}>
        """.trimIndent(),
        Placeholder.component("reason", reason ?: Component.text("No reason provided")),
    )

    val createBanDialogTitle = Component.text("Ban Player")

    val defaultBanReason = "Griefing"

    val banPlayerNameInputLabel = requiredField("Player Name")

    val banReasonInputLabel = requiredField("Reason (shown to player)")

    val banAdditionalInfoInputLabel = Component.text("Additional Info/Context")

    val confirmBanButton = Component.text("Ban Player", errorColor)

    val confirmBanButtonHover = Component.text("Click to ban the player")

    fun playerHasBeenBanned(name: String) = mm(
        "<${Hex.SUCCESS}><${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> has been banned</${Hex.SUCCESS}>",
        Placeholder.unparsed("name", name),
    )

    fun clickToEditBan(url: String): Component {
        val link = Component
            .text("here", linkColor)
            .decorate(TextDecoration.UNDERLINED)
            .clickEvent(ClickEvent.openUrl(url))
            .hoverEvent(
                HoverEvent.showText(
                    Component.text(url, dynamicColor).decorate(TextDecoration.UNDERLINED),
                ),
            )
        return mm(
            "<${Hex.SECONDARY}>Click <link> to edit the ban or add additional information</${Hex.SECONDARY}>",
            Placeholder.component("link", link),
        )
    }
}
