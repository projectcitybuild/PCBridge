package com.projectcitybuild.pcbridge.features.chatbadge.hooks.decorators

import com.projectcitybuild.pcbridge.features.chatbadge.domain.repositories.ChatBadgeRepository
import com.projectcitybuild.pcbridge.runtime.chat.ChatIconStyler
import com.projectcitybuild.pcbridge.runtime.chat.decorators.ChatSender
import com.projectcitybuild.pcbridge.runtime.chat.decorators.ChatSenderDecorator
import net.kyori.adventure.text.Component

class ChatBadgeDecorator(
    private val chatBadgeRepository: ChatBadgeRepository,
    iconStylers: () -> List<ChatIconStyler> = { emptyList() },
) : ChatSenderDecorator {
    private val iconStylers by lazy(iconStylers)

    override suspend fun decorate(prev: ChatSender): ChatSender {
        val badge = chatBadgeRepository.getComponent(prev.sender.uniqueId)
        val unstyled = badge.icon.takeIf { badge.hasBadges }
        val icon = iconStylers
            .fold(unstyled) { styled, styler -> styler.chatIcon(prev.sender, styled ?: badge.icon) ?: styled }
            ?.hoverEvent(badge.icon.hoverEvent())
            ?: return prev

        return prev.copy(
            sourceDisplayName =
                Component.text()
                    .append(icon, Component.space(), prev.sourceDisplayName)
                    .build(),
        )
    }
}
