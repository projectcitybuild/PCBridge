package com.projectcitybuild.pcbridge.features.cosmetics.effects.text.hooks.decorators

import com.projectcitybuild.pcbridge.features.cosmetics.effects.text.domain.TextSlots
import com.projectcitybuild.pcbridge.features.cosmetics.wardrobe.Wardrobe
import com.projectcitybuild.pcbridge.runtime.chat.decorators.ChatSender
import com.projectcitybuild.pcbridge.runtime.chat.decorators.ChatSenderDecorator
import net.kyori.adventure.text.Component

/**
 * Puts the icon and the title before the name.
 */
class ChatTitleDecorator(
    private val wardrobe: Wardrobe,
) : ChatSenderDecorator {
    override suspend fun decorate(prev: ChatSender): ChatSender {
        val uuid = prev.sender.uniqueId
        val parts = listOfNotNull(
            wardrobe.worn(uuid, TextSlots.CHAT_ICON),
            wardrobe.worn(uuid, TextSlots.TITLE),
        )
        if (parts.isEmpty()) return prev

        return prev.copy(
            sourceDisplayName = Component.text()
                .append(parts.flatMap { listOf(it, Component.space()) })
                .append(prev.sourceDisplayName)
                .build(),
        )
    }
}
