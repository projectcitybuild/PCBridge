package com.projectcitybuild.pcbridge.core.l10n

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder

class VotesStrings internal constructor() {
    fun announcement(
        playerName: String,
        serviceName: String,
    ) = mm(
        "<${Hex.SECONDARY}><${Hex.DYNAMIC}><player></${Hex.DYNAMIC}> voted for the server on " +
            "<${Hex.DYNAMIC}><service></${Hex.DYNAMIC}>!</${Hex.SECONDARY}>",
        Placeholder.unparsed("player", playerName),
        Placeholder.unparsed("service", serviceName),
    )
}
