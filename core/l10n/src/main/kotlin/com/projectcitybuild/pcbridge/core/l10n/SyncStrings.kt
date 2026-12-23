package com.projectcitybuild.pcbridge.core.l10n

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder

class SyncStrings internal constructor() {
    val syncFetchingPlayerData = mm("<${Hex.SECONDARY}>Fetching player data...</${Hex.SECONDARY}>")

    fun syncFetchingPlayerDataFor(name: String) = mm(
        "<${Hex.SECONDARY}>Fetching player data for <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}>...</${Hex.SECONDARY}>",
        Placeholder.unparsed("name", name),
    )

    val syncPlayerDataSynced = mm("<${Hex.SUCCESS}>Player data synced</${Hex.SUCCESS}>")

    val syncAccountSynced = mm("<${Hex.SUCCESS}>Your account has been synced</${Hex.SUCCESS}>")
}
