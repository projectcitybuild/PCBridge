package com.projectcitybuild.pcbridge.features.cosmetics.effects.text.domain

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextComponent
import net.kyori.adventure.text.format.TextColor
import kotlin.math.max

/**
 * Colors text with one color, or with a gradient of more colors.
 */
class ColorStyle(
    colors: List<Int>,
) {
    private val colors = colors.map { TextColor.color(it) }

    init {
        require(this.colors.isNotEmpty()) { "A color style must have a color" }
    }

    /**
     * Keeps the click events, the hover events and the colors that [component]
     * has already.
     */
    fun apply(component: Component): Component {
        if (colors.size == 1) return component.colorIfAbsent(colors.single())
        return Painter(length = component.textLength()).paint(component)
    }

    /**
     * Makes a maximum of [MAX_SEGMENTS] parts, because each part increases the
     * size of the message for each player who receives it.
     */
    private inner class Painter(
        private val length: Int,
    ) {
        private var position = 0

        fun paint(component: Component): Component {
            if (component.color() != null) {
                position += component.textLength()
                return component
            }
            if (component !is TextComponent) {
                return component.colorIfAbsent(colorAt(position)).children(component.children().map(::paint))
            }
            val content = split(component.content())
            return component.content("").children(content + component.children().map(::paint))
        }

        private fun split(content: String): List<Component> {
            val parts = mutableListOf<Pair<TextColor, StringBuilder>>()
            // Code points, because an emoji can have two characters.
            content.codePoints().forEach { codePoint ->
                val color = colorAt(position++)
                if (parts.lastOrNull()?.first != color) parts.add(color to StringBuilder())
                parts.last().second.appendCodePoint(codePoint)
            }
            return parts.map { (color, text) -> Component.text(text.toString(), color) }
        }

        private fun colorAt(position: Int): TextColor {
            val segments = minOf(length, MAX_SEGMENTS)
            val segment = if (length == 0) 0 else position * segments / length
            val progress = segment.toFloat() / max(1, segments - 1) * (colors.size - 1)
            val index = progress.toInt().coerceIn(0, colors.size - 2)
            return TextColor.lerp((progress - index).coerceIn(0f, 1f), colors[index], colors[index + 1])
        }
    }

    private companion object {
        const val MAX_SEGMENTS = 24
    }
}

private fun Component.textLength(): Int {
    val own = (this as? TextComponent)?.content().orEmpty()
    return own.codePointCount(0, own.length) + children().sumOf { it.textLength() }
}
