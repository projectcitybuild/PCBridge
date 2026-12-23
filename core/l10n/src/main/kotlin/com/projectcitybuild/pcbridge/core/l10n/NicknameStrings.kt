package com.projectcitybuild.pcbridge.core.l10n

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder

class NicknameStrings internal constructor() {
    val errorInvalid =
        mm(
            "<${Hex.ERROR}>A nickname must be 1 to 16 letters, numbers or underscores</${Hex.ERROR}>",
        )

    val errorTaken =
        mm(
            "<${Hex.ERROR}>Another player uses that name</${Hex.ERROR}>",
        )

    val errorOthersNotAllowed =
        mm(
            "<${Hex.ERROR}>You cannot change the nickname of another player</${Hex.ERROR}>",
        )

    val none =
        mm(
            "<${Hex.SECONDARY}>You do not have a nickname</${Hex.SECONDARY}>",
        )

    fun current(nickname: String) = mm(
        "<${Hex.SECONDARY}>Your nickname is <${Hex.DYNAMIC}><nickname></${Hex.DYNAMIC}></${Hex.SECONDARY}>",
        Placeholder.unparsed("nickname", nickname),
    )

    fun changed(
        name: String,
        nickname: String,
    ) = mm(
        "<${Hex.SUCCESS}>The nickname of <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> is now " +
            "<${Hex.DYNAMIC}><nickname></${Hex.DYNAMIC}></${Hex.SUCCESS}>",
        Placeholder.unparsed("name", name),
        Placeholder.unparsed("nickname", nickname),
    )

    fun cleared(name: String) = mm(
        "<${Hex.SUCCESS}>Removed the nickname of <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}></${Hex.SUCCESS}>",
        Placeholder.unparsed("name", name),
    )
}
