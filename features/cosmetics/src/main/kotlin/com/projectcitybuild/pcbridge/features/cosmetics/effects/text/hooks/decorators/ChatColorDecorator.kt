package com.projectcitybuild.pcbridge.features.cosmetics.effects.text.hooks.decorators

import com.projectcitybuild.pcbridge.features.cosmetics.effects.text.domain.TextSlots
import com.projectcitybuild.pcbridge.features.cosmetics.wardrobe.Wardrobe
import com.projectcitybuild.pcbridge.runtime.chat.decorators.ChatMessage
import com.projectcitybuild.pcbridge.runtime.chat.decorators.ChatMessageDecorator

class ChatColorDecorator(
    private val wardrobe: Wardrobe,
) : ChatMessageDecorator {
    override suspend fun decorate(prev: ChatMessage): ChatMessage {
        val style = wardrobe.worn(prev.sender.uniqueId, TextSlots.CHAT_COLOR) ?: return prev
        return prev.copy(message = style.apply(prev.message))
    }
}
