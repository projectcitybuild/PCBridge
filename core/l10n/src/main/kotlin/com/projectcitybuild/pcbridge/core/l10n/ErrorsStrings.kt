package com.projectcitybuild.pcbridge.core.l10n

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder

class ErrorsStrings internal constructor() {
    val errorOnlyPlayersCanUseThisCommand = mm("<${Hex.ERROR}>Only players can use this command</${Hex.ERROR}>")

    val errorNewNameCannotBeEmpty = mm("<${Hex.ERROR}>Error: New name cannot be empty</${Hex.ERROR}>")

    fun errorWithMessage(message: String?) = mm(
        "<${Hex.ERROR}>Error: <${Hex.DYNAMIC}><message></${Hex.DYNAMIC}></${Hex.ERROR}>",
        Placeholder.unparsed("message", message ?: "Unknown error"),
    )

    fun invalidArgumentValue(value: String) = mm(
        "<${Hex.ERROR}>Invalid value: <${Hex.DYNAMIC}><value></${Hex.DYNAMIC}></${Hex.ERROR}>",
        Placeholder.unparsed("value", value),
    )

    fun errorPlayerNotFound(name: String) = mm(
        "<${Hex.ERROR}>Player <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> not found</${Hex.ERROR}>",
        Placeholder.unparsed("name", name),
    )

    fun commandError(message: String?) = mm(
        "<${Hex.ERROR}><${Hex.DYNAMIC}><message></${Hex.DYNAMIC}></${Hex.ERROR}>",
        Placeholder.unparsed("message", message ?: "Unknown error"),
    )

    fun commandErrorWithPrefix(message: String) = mm(
        "<${Hex.ERROR}>Error: <${Hex.DYNAMIC}><message></${Hex.DYNAMIC}></${Hex.ERROR}>",
        Placeholder.unparsed("message", message),
    )

    fun commandErrorWithPrefix(message: Component) = mm(
        "<${Hex.ERROR}>Error: <message></${Hex.ERROR}>",
        Placeholder.component("message", message),
    )

    val commandErrorValidationFailed = commandErrorWithPrefix("Validation failed")

    val commandErrorNotFound = commandErrorWithPrefix("Not Found")

    val commandErrorNotPermitted = commandErrorWithPrefix("Not permitted to perform this action")

    val commandErrorConflict = commandErrorWithPrefix("Conflict")

    fun commandErrorCooldown(seconds: Long) = mm(
        "<${Hex.ERROR}>Error: Please wait <${Hex.DYNAMIC}><seconds></${Hex.DYNAMIC}> seconds before trying again</${Hex.ERROR}>",
        Placeholder.unparsed("seconds", seconds.toString()),
    )

    val commandUnexpectedError = commandError("An unexpected error occurred")

    val commandInterrupted = mm(
        "<${Hex.WARNING}>PCBridge reloaded before your command completed. Check the result before you try again</${Hex.WARNING}>",
    )

    fun errorWorldNotFound(name: String) = mm(
        "<${Hex.ERROR}>Could not find world <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}></${Hex.ERROR}>",
        Placeholder.unparsed("name", name),
    )
}
