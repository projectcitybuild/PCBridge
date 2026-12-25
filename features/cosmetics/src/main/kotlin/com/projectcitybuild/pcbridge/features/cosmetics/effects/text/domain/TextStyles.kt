package com.projectcitybuild.pcbridge.features.cosmetics.effects.text.domain

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextColor

/**
 * A name in the tab list, with optional symbols around it.
 */
class TabNameStyle(
    private val color: ColorStyle,
    private val prefix: String = "",
    private val suffix: String = "",
) {
    fun apply(name: String): Component = color.apply(Component.text(prefix + name + suffix))
}

/**
 * The message when a player joins or leaves. The name of the player is between
 * [before] and [after].
 */
class ConnectionMessageStyle(
    private val before: String,
    private val after: String,
    private val color: Int,
    private val nameColor: Int,
) {
    fun render(name: String): Component = Component.text(before, TextColor.color(color))
        .append(Component.text(name, TextColor.color(nameColor)))
        .append(Component.text(after))
}
