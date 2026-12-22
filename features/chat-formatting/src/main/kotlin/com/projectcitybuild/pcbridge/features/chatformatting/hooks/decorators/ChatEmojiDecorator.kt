package com.projectcitybuild.pcbridge.features.chatformatting.hooks.decorators

import com.projectcitybuild.pcbridge.features.chatformatting.domain.repositories.EmojiRepository
import com.projectcitybuild.pcbridge.runtime.chat.decorators.ChatMessage
import com.projectcitybuild.pcbridge.runtime.chat.decorators.ChatMessageDecorator
import net.kyori.adventure.text.Component

class ChatEmojiDecorator(
    private val emojiRepository: EmojiRepository,
) : ChatMessageDecorator {
    override suspend fun decorate(prev: ChatMessage): ChatMessage {
        val emojiPattern = emojiRepository.emojiPattern ?: return prev

        return prev.copy(
            message =
                prev.message.replaceText { builder ->
                    builder.match(emojiPattern).replacement { match, _ ->
                        val replaced = emojiRepository.emoji(match.group()) ?: match.group()
                        Component.text(replaced)
                    }
                },
        )
    }
}
