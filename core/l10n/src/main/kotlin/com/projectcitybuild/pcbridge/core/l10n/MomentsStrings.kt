package com.projectcitybuild.pcbridge.core.l10n

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder

class MomentsStrings internal constructor() {
    val fireworksStarted = mm(
        "<${Hex.LINK}>A firework show started. Look up!</${Hex.LINK}>",
    )

    fun fireworksStartedBy(name: String) = mm(
        "<${Hex.LINK}><${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> started a firework show. Look up!</${Hex.LINK}>",
        Placeholder.unparsed("name", name),
    )

    val partyStarted = mm(
        "<${Hex.LINK}>A party started for all players!</${Hex.LINK}>",
    )

    fun partyStartedBy(name: String) = mm(
        "<${Hex.LINK}><${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> started a party for all players!</${Hex.LINK}>",
        Placeholder.unparsed("name", name),
    )

    val fireworksBar = mm("<${Hex.LINK}>Firework show</${Hex.LINK}>")

    val partyBar = mm("<${Hex.LINK}>Party time</${Hex.LINK}>")

    val stopped = mm(
        "<${Hex.SUCCESS}>Stopped the moment</${Hex.SUCCESS}>",
    )

    val errorAlreadyRunning = mm(
        "<${Hex.ERROR}>A moment is already in progress</${Hex.ERROR}>",
    )

    val errorNotRunning = mm(
        "<${Hex.ERROR}>No moment is in progress</${Hex.ERROR}>",
    )
}
