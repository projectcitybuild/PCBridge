package com.projectcitybuild.pcbridge.core.l10n

import net.kyori.adventure.text.Component

class ChatBadgeStrings internal constructor() {
    val chatBadgeHeader = Component.text("Badges", linkColor)

    val chatBadgeDivider = Component.text("---", secondaryColor)

    val noBadges = Component.text("This player has no badges", secondaryColor)

    /**
     * @param placement 1 for first place, or null if the trophy is not for a placement
     */
    fun trophyName(
        eventTitle: String,
        placement: Int?,
    ): String = if (placement == null) eventTitle else "$eventTitle (${ordinal(placement)} place)"

    private fun ordinal(number: Int): String {
        val suffix = when {
            number % 100 in 11..13 -> "th"
            number % 10 == 1 -> "st"
            number % 10 == 2 -> "nd"
            number % 10 == 3 -> "rd"
            else -> "th"
        }
        return "$number$suffix"
    }
}
