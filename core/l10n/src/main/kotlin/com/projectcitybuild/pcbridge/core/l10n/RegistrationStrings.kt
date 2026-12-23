package com.projectcitybuild.pcbridge.core.l10n

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder

class RegistrationStrings internal constructor() {
    val verifyRegistrationDialogTitle = Component.text("Enter Code")

    val registrationCodeInputLabel = requiredField("Code")

    val verifyRegistrationButton = Component.text("Verify")

    val errorNoRegisterEmailSpecified =
        mm(
            "<${Hex.ERROR}>Please specify an email address to receive your registration code</${Hex.ERROR}>" +
                "<newline><${Hex.SECONDARY}>Example usage: <bold>/register your@email.com</bold></${Hex.SECONDARY}>",
        )

    val errorNoCodeSpecified = mm("<${Hex.ERROR}>You did not specify a code</${Hex.ERROR}>")

    val errorCodeInvalidOrExpired = mm("<${Hex.ERROR}>Code is invalid or expired</${Hex.ERROR}>")

    fun codeHasBeenEmailedTo(email: String) = mm(
        "A code has been emailed to <${Hex.DYNAMIC}><email></${Hex.DYNAMIC}>.<newline>Please type " +
            "the code below to finish registration.",
        Placeholder.unparsed("email", email),
    )

    val codeHasBeenEmailed = mm("Please type in the code emailed to you to finish registration.")

    val registrationComplete = mm("<${Hex.SUCCESS}>Registration complete! Your account will be synced momentarily...</${Hex.SUCCESS}>")
}
