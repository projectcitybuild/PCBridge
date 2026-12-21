package com.projectcitybuild.pcbridge.features.mail.domain.services

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.MiniMessage
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver
import net.kyori.adventure.text.minimessage.tag.standard.StandardTags

/**
 * Parses the subject and body of player mail as MiniMessage.
 *
 * Players write mail, so this parser only accepts tags that change how text looks.
 * It does not accept tags that make text interactive (click, hover, insertion) or
 * that load other content. Unsupported tags show as plain text.
 *
 * Keep this tag list the same as resources/js/lib/mail-minimessage.ts in pcb-web,
 * so that mail shows the same in-game and on the website.
 */
object MailMiniMessage {
    private val miniMessage = MiniMessage
        .builder()
        .tags(
            TagResolver.resolver(
                StandardTags.color(),
                StandardTags.decorations(),
                StandardTags.gradient(),
                StandardTags.rainbow(),
                StandardTags.transition(),
                StandardTags.reset(),
                StandardTags.newline(),
            ),
        ).build()

    fun parse(text: String): Component = try {
        miniMessage.deserialize(text)
    } catch (_: Exception) {
        // Non-strict parsing does not normally fail, but mail must always show
        Component.text(text)
    }
}
