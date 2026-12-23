package com.projectcitybuild.pcbridge.core.l10n

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder

class WhoisStrings internal constructor() {
    fun realName(
        nickname: String,
        name: String,
    ) = mm(
        "<${Hex.SECONDARY}><${Hex.DYNAMIC}><nickname></${Hex.DYNAMIC}> is " +
            "<${Hex.DYNAMIC}><name></${Hex.DYNAMIC}></${Hex.SECONDARY}>",
        Placeholder.unparsed("nickname", nickname),
        Placeholder.unparsed("name", name),
    )

    fun notFound(nickname: String) = mm(
        "<${Hex.ERROR}>No online player has the nickname <${Hex.DYNAMIC}><nickname></${Hex.DYNAMIC}></${Hex.ERROR}>",
        Placeholder.unparsed("nickname", nickname),
    )
}
