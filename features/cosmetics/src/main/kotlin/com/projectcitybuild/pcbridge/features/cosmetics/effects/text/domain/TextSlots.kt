package com.projectcitybuild.pcbridge.features.cosmetics.effects.text.domain

import com.projectcitybuild.pcbridge.features.cosmetics.catalogue.CosmeticSettingsReader
import com.projectcitybuild.pcbridge.features.cosmetics.catalogue.CosmeticSlot
import net.kyori.adventure.text.Component

object TextSlots {
    val NAME_COLOR = CosmeticSlot("name_color", "Name color", preview = { it.apply(Component.text(SAMPLE_NAME)) }) {
        it.colorStyle()
    }
    val TAB_NAME = CosmeticSlot("tab_name", "Tab list name", preview = { it.apply(SAMPLE_NAME) }) {
        TabNameStyle(
            color = it.colorStyle(),
            prefix = it.optionalText("prefix", maxLength = 8),
            suffix = it.optionalText("suffix", maxLength = 8),
        )
    }
    val TITLE = CosmeticSlot<Component>("title", "Chat title", preview = { it }) {
        it.colorStyle().apply(Component.text("[${it.text("text", maxLength = 24)}]"))
    }
    val CHAT_ICON = CosmeticSlot<Component>("chat_icon", "Chat icon", preview = { it }) {
        it.colorStyle().apply(Component.text(it.text("icon", maxLength = 4)))
    }
    val CHAT_COLOR = CosmeticSlot("chat_color", "Chat color", preview = { it.apply(Component.text(SAMPLE_MESSAGE)) }) {
        it.colorStyle()
    }
    val JOIN_MESSAGE = connectionMessage("join_message", "Join message")
    val LEAVE_MESSAGE = connectionMessage("leave_message", "Leave message")

    val all = listOf(NAME_COLOR, TAB_NAME, TITLE, CHAT_ICON, CHAT_COLOR, JOIN_MESSAGE, LEAVE_MESSAGE)

    private fun connectionMessage(
        name: String,
        displayName: String,
    ) = CosmeticSlot(name, displayName, preview = { it.render(SAMPLE_NAME) }) {
        ConnectionMessageStyle(
            before = it.optionalText("before", maxLength = 60),
            after = it.optionalText("after", maxLength = 60),
            color = it.color("color"),
            nameColor = it.color("name_color"),
        )
    }

    private fun CosmeticSettingsReader.colorStyle() = ColorStyle(colors("colors", max = 8))
}

private const val SAMPLE_NAME = "Your name"
private const val SAMPLE_MESSAGE = "Hello from Project City Build!"
