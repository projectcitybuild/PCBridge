package com.projectcitybuild.pcbridge.features.chatformatting

import com.projectcitybuild.pcbridge.features.chatformatting.domain.repositories.EmojiRepository
import com.projectcitybuild.pcbridge.features.chatformatting.hooks.commands.WhoisCommand
import com.projectcitybuild.pcbridge.features.chatformatting.hooks.decorators.ChatEmojiDecorator
import com.projectcitybuild.pcbridge.features.chatformatting.hooks.decorators.ChatUrlDecorator
import com.projectcitybuild.pcbridge.features.chatformatting.hooks.listeners.EmojiConfigListener
import com.projectcitybuild.pcbridge.runtime.features.paperFeature
import org.bukkit.plugin.java.JavaPlugin
import org.koin.core.module.dsl.factoryOf
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.module

val chatFormattingModule =
    module {
        paperFeature("chat-formatting") {
            commands(get<WhoisCommand>())
            listeners(get<EmojiConfigListener>())
            chatMessageDecorator(get<ChatEmojiDecorator>(), priority = 100)
            chatMessageDecorator(get<ChatUrlDecorator>(), priority = 200)
        }

        factoryOf(::ChatEmojiDecorator)
        factoryOf(::ChatUrlDecorator)
        factoryOf(::EmojiConfigListener)
        singleOf(::EmojiRepository)
        factory { WhoisCommand(plugin = get<JavaPlugin>(), server = get()) }
    }
