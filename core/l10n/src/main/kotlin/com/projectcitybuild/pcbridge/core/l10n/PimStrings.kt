package com.projectcitybuild.pcbridge.core.l10n

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder

class PimStrings internal constructor() {
    fun opElevationAlreadyActive(remaining: String?) = mm(
        "<${Hex.ERROR}>Error: You are already OP elevated (remaining: <${Hex.DYNAMIC}><remaining></${Hex.DYNAMIC}>)</${Hex.ERROR}>",
        Placeholder.unparsed("remaining", remaining ?: "unknown"),
    )

    val opElevationNotActive = mm("<${Hex.SECONDARY}>You are not currently OP elevated</${Hex.SECONDARY}>")

    fun opElevationActive(remaining: String?) = mm(
        "<${Hex.SECONDARY}>You are OP elevated (remaining: <${Hex.DYNAMIC}><remaining></${Hex.DYNAMIC}>)</${Hex.SECONDARY}>",
        Placeholder.unparsed("remaining", remaining ?: "unknown"),
    )

    val errorOpElevationReasonRequired = mm("<${Hex.ERROR}>Error: elevation reason is required</${Hex.ERROR}>")

    fun rolesSet(roles: String) = mm(
        "<${Hex.SUCCESS}>Your roles have been set to <${Hex.DYNAMIC}><roles></${Hex.DYNAMIC}></${Hex.SUCCESS}>" +
            "<newline><${Hex.SECONDARY}>Use /sync or reconnect to revert this</${Hex.SECONDARY}>",
        Placeholder.unparsed("roles", roles),
    )

    val opElevationDialogTitle = Component.text("Warning")

    val opElevationWarning = mm(
        """
        #<${Hex.WARNING}><b>You are about to receive temporary Operator (OP) privileges.</b></${Hex.WARNING}>
        #
        #• <${Hex.LINK}>Full administrative permissions</${Hex.LINK}> will be granted.
        #• Your OP status will be <${Hex.LINK}>automatically revoked</${Hex.LINK}> after the set duration.
        #• You may revoke it early at any time with: <${Hex.LINK}><b>/pim op revoke</b></${Hex.LINK}>
        #
        #<${Hex.WARNING}><b>⚠ IMPORTANT</b></${Hex.WARNING}>
        #<i>
        #OP privileges bypass the normal permission system. They may override protections or cause unintended behavior.
        #
        #Please revoke your OP status as soon as your task is complete.
        #</i>
        """.trimMargin("#"),
    )

    val opElevationReasonInputLabel = requiredField("Reason for Elevation")

    val opElevationConfirmButton = Component.text("I understand.")

    val opElevationRevoked = mm("<${Hex.SUCCESS}><i>OP elevation was revoked</i></${Hex.SUCCESS}>")

    val opElevationExpired = mm("<${Hex.SECONDARY}><i>OP elevation expired</i></${Hex.SECONDARY}>")

    fun opElevationGranted(remainingTime: String) = mm(
        "<${Hex.SUCCESS}>OP status granted (remaining: <${Hex.DYNAMIC}><remaining></${Hex.DYNAMIC}>)</${Hex.SUCCESS}>",
        Placeholder.unparsed("remaining", remainingTime),
    )
}
