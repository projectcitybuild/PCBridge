package com.projectcitybuild.pcbridge.features.cosmetics.moments.domain

import com.projectcitybuild.pcbridge.core.l10n.l10n
import net.kyori.adventure.text.Component
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/**
 * An event that all players see.
 */
enum class Moment(
    val duration: Duration,
) {
    FIREWORKS(2.minutes) {
        override val bar get() = l10n.moments.fireworksBar

        override fun announcement(sponsor: String?) =
            if (sponsor == null) l10n.moments.fireworksStarted else l10n.moments.fireworksStartedBy(sponsor)
    },

    PARTY(10.minutes) {
        override val bar get() = l10n.moments.partyBar

        override fun announcement(sponsor: String?) =
            if (sponsor == null) l10n.moments.partyStarted else l10n.moments.partyStartedBy(sponsor)
    },
    ;

    abstract val bar: Component

    abstract fun announcement(sponsor: String?): Component
}
