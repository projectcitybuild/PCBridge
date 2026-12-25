package com.projectcitybuild.pcbridge.features.cosmetics.wardrobe.hooks.dialogs

import net.kyori.adventure.key.Key

/**
 * What a button of the wardrobe menu does. The client sends the key of the
 * button, thus a player can send each key without the menu.
 */
sealed interface WardrobeAction {
    data object OpenHome : WardrobeAction

    data class OpenSlot(val slot: String) : WardrobeAction

    data class Equip(val cosmeticId: String) : WardrobeAction

    data class Unequip(val slot: String) : WardrobeAction

    data class ShowOthers(val isShown: Boolean) : WardrobeAction

    fun toKey(): Key = Key.key(
        NAMESPACE,
        PATH + when (this) {
            is OpenHome -> "home"
            is OpenSlot -> "slot/$slot"
            is Equip -> "equip/$cosmeticId"
            is Unequip -> "unequip/$slot"
            is ShowOthers -> "others/$isShown"
        },
    )

    companion object {
        private const val NAMESPACE = "pcbridge"
        private const val PATH = "dialogs/wardrobe/"

        /**
         * @return null if the key is not of the wardrobe menu.
         */
        fun fromKey(key: Key): WardrobeAction? {
            if (key.namespace() != NAMESPACE || !key.value().startsWith(PATH)) return null

            val action = key.value().removePrefix(PATH)
            val value = action.substringAfter('/', missingDelimiterValue = "")
            return when (action.substringBefore('/')) {
                "home" -> OpenHome
                "slot" -> OpenSlot(value)
                "equip" -> Equip(value)
                "unequip" -> Unequip(value)
                "others" -> value.toBooleanStrictOrNull()?.let(::ShowOthers)
                else -> null
            }
        }
    }
}
