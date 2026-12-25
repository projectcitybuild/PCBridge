package com.projectcitybuild.pcbridge.core.l10n

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder

class PhotoStrings internal constructor() {
    fun posed(minutes: Long) = mm(
        "<${Hex.SUCCESS}>Your pose stays here for <${Hex.DYNAMIC}><minutes></${Hex.DYNAMIC}> minutes. " +
            "Use /photo end to remove it</${Hex.SUCCESS}>",
        Placeholder.unparsed("minutes", minutes.toString()),
    )

    val ended = mm(
        "<${Hex.SECONDARY}>Your photo pose was removed</${Hex.SECONDARY}>",
    )

    val errorNoPose = mm(
        "<${Hex.ERROR}>You do not have a photo pose. Use /photo pose first</${Hex.ERROR}>",
    )

    val errorNotPossible = mm(
        "<${Hex.ERROR}>You cannot make a photo pose here</${Hex.ERROR}>",
    )
}
