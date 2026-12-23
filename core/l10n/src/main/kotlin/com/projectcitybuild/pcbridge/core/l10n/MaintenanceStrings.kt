package com.projectcitybuild.pcbridge.core.l10n

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder

class MaintenanceStrings internal constructor() {
    val maintenanceConnectionDenied =
        mm("<bold>Server Maintenance</bold><newline><newline><${Hex.SECONDARY}>Please try again later</${Hex.SECONDARY}>")

    val maintenanceMotd = mm("<${Hex.WARNING}>Server maintenance - be right back!</${Hex.WARNING}>")

    val maintenanceReminder = mm("<italic><${Hex.WARNING}>[Reminder] Maintenance mode is currently ON</${Hex.WARNING}></italic>")

    val maintenanceNotSaved = mm(
        "<${Hex.WARNING}>Maintenance mode changed, but it could not be saved. " +
            "If the server crashes, the change can be lost.</${Hex.WARNING}>",
    )

    fun maintenanceAlreadyInState(enabled: Boolean) = mm(
        "<${Hex.ERROR}>Maintenance mode is already <${Hex.DYNAMIC}><state></${Hex.DYNAMIC}></${Hex.ERROR}>",
        Placeholder.unparsed("state", enabled.onOff()),
    )

    fun maintenanceModeChanged(enabled: Boolean) = mm(
        "<${Hex.SUCCESS}>Maintenance mode is now <${Hex.DYNAMIC}><state></${Hex.DYNAMIC}></${Hex.SUCCESS}>",
        Placeholder.unparsed("state", enabled.onOff()),
    )

    fun maintenanceStatus(enabled: Boolean) = mm(
        "<${Hex.SECONDARY}>Maintenance mode is currently <${Hex.DYNAMIC}><state></${Hex.DYNAMIC}></${Hex.SECONDARY}>",
        Placeholder.unparsed("state", enabled.onOff()),
    )
}
