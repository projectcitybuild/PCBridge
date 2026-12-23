package com.projectcitybuild.pcbridge.core.l10n

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.event.HoverEvent
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder

class MailStrings internal constructor() {
    val inboxTitle = mm("<${Hex.SECONDARY}>--- <${Hex.DYNAMIC}>Your Mail</${Hex.DYNAMIC}> ---</${Hex.SECONDARY}>")

    val inboxFooter = mm("<${Hex.SECONDARY}>---</${Hex.SECONDARY}>")

    val noMailFound = mm("<${Hex.SECONDARY}>You have no mail</${Hex.SECONDARY}>")

    fun inboxItem(
        subject: Component,
        sender: String,
        receivedAt: String,
        isUnread: Boolean,
        isAnnouncement: Boolean,
        isSystem: Boolean,
    ) = mm(
        "<status> <tag><${Hex.DYNAMIC}><subject></${Hex.DYNAMIC}> " +
            "<${Hex.SECONDARY}>from <${Hex.DYNAMIC}><sender></${Hex.DYNAMIC}> " +
            "(<${Hex.DYNAMIC}><received-at></${Hex.DYNAMIC}>)</${Hex.SECONDARY}>",
        Placeholder.component(
            "status",
            if (isUnread) {
                mm("<${Hex.WARNING}>●</${Hex.WARNING}>")
            } else {
                mm("<${Hex.SECONDARY}>○</${Hex.SECONDARY}>")
            },
        ),
        Placeholder.component(
            "tag",
            when {
                isAnnouncement -> mm("<${Hex.LINK}>[Announcement]</${Hex.LINK}> ")
                isSystem -> mm("<${Hex.SECONDARY}>[System]</${Hex.SECONDARY}> ")
                else -> Component.empty()
            },
        ),
        Placeholder.component("subject", subject),
        Placeholder.unparsed("sender", sender),
        Placeholder.unparsed("received-at", receivedAt),
    )

    val inboxItemHover = Component.text("Click to read")

    fun mailContent(
        subject: Component,
        sender: String,
        receivedAt: String,
        body: Component,
    ) = mm(
        "<${Hex.SECONDARY}>--- <${Hex.DYNAMIC}><subject></${Hex.DYNAMIC}> ---</${Hex.SECONDARY}><newline>" +
            "<${Hex.SECONDARY}>From: <${Hex.DYNAMIC}><sender></${Hex.DYNAMIC}></${Hex.SECONDARY}><newline>" +
            "<${Hex.SECONDARY}>Received: <${Hex.DYNAMIC}><received-at></${Hex.DYNAMIC}></${Hex.SECONDARY}><newline>" +
            "<newline><white><body></white><newline><newline>" +
            "<${Hex.SECONDARY}>---</${Hex.SECONDARY}> <back>",
        Placeholder.component("subject", subject),
        Placeholder.unparsed("sender", sender),
        Placeholder.unparsed("received-at", receivedAt),
        Placeholder.component("body", body),
        Placeholder.component("back", backToInboxButton),
    )

    val unknownReceivedAt = "Unknown date"

    fun unreadMailOnJoin(count: Int) = mm(
        "<${Hex.WARNING}>You have <${Hex.DYNAMIC}><count></${Hex.DYNAMIC}> unread mail</${Hex.WARNING}> <button>",
        Placeholder.unparsed("count", count.toString()),
        Placeholder.component("button", viewInboxButton),
    )

    fun newMailReceived(sender: String) = mm(
        "<${Hex.WARNING}>You received new mail from <${Hex.DYNAMIC}><sender></${Hex.DYNAMIC}></${Hex.WARNING}> <button>",
        Placeholder.unparsed("sender", sender),
        Placeholder.component("button", viewInboxButton),
    )

    val newAnnouncementReceived get() = mm(
        "<${Hex.WARNING}>There is a new announcement</${Hex.WARNING}> <button>",
        Placeholder.component("button", viewInboxButton),
    )

    val newSystemMailReceived get() = mm(
        "<${Hex.WARNING}>You received a new system message</${Hex.WARNING}> <button>",
        Placeholder.component("button", viewInboxButton),
    )

    private val viewInboxButton get() = Component
        .text("[View mail]", linkColor)
        .clickEvent(ClickEvent.runCommand("/mail list"))
        .hoverEvent(HoverEvent.showText(Component.text("Click to open your inbox")))

    private val backToInboxButton get() = Component
        .text("[Back to inbox]", linkColor)
        .clickEvent(ClickEvent.runCommand("/mail list"))
        .hoverEvent(HoverEvent.showText(Component.text("Click to open your inbox")))

    fun mailSent(recipient: String) = mm(
        "<${Hex.SUCCESS}>Mail sent to <${Hex.DYNAMIC}><recipient></${Hex.DYNAMIC}></${Hex.SUCCESS}>",
        Placeholder.unparsed("recipient", recipient),
    )

    val errorMailNotFound = mm("<${Hex.ERROR}>Error: Mail not found</${Hex.ERROR}>")

    fun errorRecipientNotFound(name: String) = mm(
        "<${Hex.ERROR}>Error: Could not find a player named <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}></${Hex.ERROR}>",
        Placeholder.unparsed("name", name),
    )

    fun errorRecipientNeverJoined(name: String) = mm(
        "<${Hex.ERROR}>Error: <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> has never joined the server</${Hex.ERROR}>",
        Placeholder.unparsed("name", name),
    )

    val errorSendingTooQuickly = mm(
        "<${Hex.ERROR}>Error: You are sending mail too quickly. Wait a minute and try again</${Hex.ERROR}>",
    )

    val errorRecipientCannotBeEmpty = mm("<${Hex.ERROR}>Error: Recipient cannot be empty</${Hex.ERROR}>")

    val errorSubjectCannotBeEmpty = mm("<${Hex.ERROR}>Error: Subject cannot be empty</${Hex.ERROR}>")

    val errorBodyCannotBeEmpty = mm("<${Hex.ERROR}>Error: Message cannot be empty</${Hex.ERROR}>")

    val sendMailDialogTitle = Component.text("Send Mail")

    val recipientInputLabel = requiredField("Recipient")

    val subjectInputLabel = requiredField("Subject")

    val bodyInputLabel = requiredField("Message")

    val sendMailButton = Component.text("Send")

    val sendMailButtonHover = Component.text("Click to send the mail")
}
