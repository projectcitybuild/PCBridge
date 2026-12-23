package com.projectcitybuild.pcbridge.core.l10n

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder

class ListsStrings internal constructor() {
    fun teleportTo(name: String) = mm(
        "Teleport to <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}>",
        Placeholder.unparsed("name", name),
    )
}
