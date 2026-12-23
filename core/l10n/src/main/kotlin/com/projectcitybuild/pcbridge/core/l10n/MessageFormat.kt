package com.projectcitybuild.pcbridge.core.l10n

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextColor
import net.kyori.adventure.text.minimessage.MiniMessage
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver

internal object Hex {
    const val ERROR = "#FF6B6B"
    const val SUCCESS = "#6BFF95"
    const val WARNING = "#FFD166"
    const val SECONDARY = "#B0B8C4"
    const val DYNAMIC = "#64D8FF"
    const val LINK = "#A78BFA"

    val ERROR_COLOR = color(ERROR)
    val WARNING_COLOR = color(WARNING)
    val SECONDARY_COLOR = color(SECONDARY)
    val DYNAMIC_COLOR = color(DYNAMIC)
    val LINK_COLOR = color(LINK)

    private fun color(hex: String) = TextColor.color(hex.removePrefix("#").toInt(16))
}

private val miniMessage = MiniMessage.miniMessage()
internal val errorColor = Hex.ERROR_COLOR
internal val warningColor = Hex.WARNING_COLOR
internal val secondaryColor = Hex.SECONDARY_COLOR
internal val dynamicColor = Hex.DYNAMIC_COLOR
internal val linkColor = Hex.LINK_COLOR

internal fun mm(
    template: String,
    vararg resolvers: TagResolver,
): Component = miniMessage.deserialize(template, *resolvers)

internal fun Boolean.onOff(): String = if (this) "ON" else "OFF"

internal fun requiredField(label: String) = Component.text(label).append(Component.text("*", errorColor))
