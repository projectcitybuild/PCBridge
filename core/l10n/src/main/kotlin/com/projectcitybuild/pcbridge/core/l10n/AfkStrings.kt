package com.projectcitybuild.pcbridge.core.l10n

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder

class AfkStrings internal constructor() {
    val afkCommandDescription = "Marks you as away from keyboard"

    fun nowAfk(name: Component) = mm(
        "<${Hex.SECONDARY}><i><name> is now AFK</i></${Hex.SECONDARY}>",
        Placeholder.component("name", name),
    )

    fun nowAfkWithMessage(
        name: Component,
        message: String,
    ) = mm(
        "<${Hex.SECONDARY}><i><name> is now AFK: <${Hex.DYNAMIC}><message></${Hex.DYNAMIC}></i></${Hex.SECONDARY}>",
        Placeholder.component("name", name),
        Placeholder.unparsed("message", message),
    )

    fun noLongerAfk(name: Component) = mm(
        "<${Hex.SECONDARY}><i><name> is no longer AFK</i></${Hex.SECONDARY}>",
        Placeholder.component("name", name),
    )
}
