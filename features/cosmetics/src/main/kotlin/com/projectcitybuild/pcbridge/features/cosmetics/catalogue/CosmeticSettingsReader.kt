package com.projectcitybuild.pcbridge.features.cosmetics.catalogue

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import org.bukkit.Material

/**
 * Reads the settings of a cosmetic. Each function throws an exception if the
 * value is not there or is not in its limits.
 *
 * PCB examines the settings too. But an incorrect value can cause lag or errors
 * for all players, thus the server does not rely on PCB.
 */
class CosmeticSettingsReader(
    private val settings: JsonObject,
    private val isItem: (Material) -> Boolean,
) {
    fun has(name: String) = settings.has(name)

    fun group(name: String) = CosmeticSettingsReader(value(name).asJsonObject, isItem)

    /**
     * @param maxLength The number of characters. An emoji is one character.
     */
    fun text(
        name: String,
        maxLength: Int,
    ): String {
        val text = value(name).asString
        require(text.codePointCount(0, text.length) <= maxLength) { "$name is longer than $maxLength" }
        require(text.none { it.isISOControl() || it == '§' }) { "$name has formatting characters" }
        return text
    }

    fun optionalText(
        name: String,
        maxLength: Int,
    ): String = if (has(name)) text(name, maxLength) else ""

    fun color(name: String): Int = value(name).asColor(name)

    fun colors(
        name: String,
        max: Int,
    ): List<Int> {
        val colors = value(name).asJsonArray.map { it.asColor(name) }
        require(colors.size in 1..max) { "$name must have 1 to $max colors" }
        return colors
    }

    fun number(
        name: String,
        range: ClosedFloatingPointRange<Double>,
    ): Double {
        val number = value(name).asDouble
        require(number in range) { "$name must be in $range" }
        return number
    }

    fun integer(
        name: String,
        range: IntRange,
    ): Int {
        val number = value(name).asDouble
        // JSON does not tell if a number is an integer
        require(number % 1.0 == 0.0 && number.toInt() in range) { "$name must be an integer in $range" }
        return number.toInt()
    }

    fun <T : Any> choice(
        name: String,
        options: Map<String, T>,
    ): T {
        val choice = value(name).asString
        return requireNotNull(options[choice]) { "$name is unknown: $choice" }
    }

    /**
     * The name of something in Minecraft, for example a sound.
     */
    fun resource(name: String): String {
        val resource = value(name).asString
        require(RESOURCE_FORMAT.matches(resource)) { "$name is not a Minecraft name: $resource" }
        return "minecraft:$resource"
    }

    /**
     * Refuses a block that has no item, for example fire. The server throws an
     * exception if it makes an item from it.
     */
    fun item(name: String): Material {
        val item = value(name).asString
        val material = Material.getMaterial(item.uppercase())
        return requireNotNull(material?.takeIf(isItem)) { "$name is not an item: $item" }
    }

    private fun value(name: String): JsonElement = requireNotNull(settings[name]?.takeUnless { it.isJsonNull }) { "$name is missing" }

    private fun JsonElement.asColor(name: String): Int {
        require(COLOR_FORMAT.matches(asString)) { "$name has an incorrect color: $asString" }
        return asString.drop(1).toInt(radix = 16)
    }

    private companion object {
        val COLOR_FORMAT = Regex("#[0-9a-fA-F]{6}")
        val RESOURCE_FORMAT = Regex("[a-z0-9_./-]{1,100}")
    }
}
