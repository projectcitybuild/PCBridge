package com.projectcitybuild.pcbridge.core.l10n

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder

class TablistStrings internal constructor() {
    fun playerPing(ping: Int) = mm(
        " <${Hex.SECONDARY}><${Hex.DYNAMIC}><ping></${Hex.DYNAMIC}></${Hex.SECONDARY}>",
        Placeholder.unparsed("ping", ping.toString()),
    )
}
