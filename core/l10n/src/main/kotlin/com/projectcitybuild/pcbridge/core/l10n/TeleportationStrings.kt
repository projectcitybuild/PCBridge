package com.projectcitybuild.pcbridge.core.l10n

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.JoinConfiguration
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.event.HoverEvent
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import kotlin.time.Duration

class TeleportationStrings internal constructor() {
    val errorNoBlockInSight = mm("<${Hex.ERROR}>There is no block in sight</${Hex.ERROR}>")

    val errorCouldNotFindSafeLocation = mm("<${Hex.ERROR}>Failed to find a safe location</${Hex.ERROR}>")

    val errorTeleportPermission = mm("<${Hex.ERROR}>You do not have permission to use this teleport option</${Hex.ERROR}>")

    val errorTeleportSelf = mm("<${Hex.ERROR}>You cannot teleport to yourself</${Hex.ERROR}>")

    val errorTeleportRequestPending = mm("<${Hex.ERROR}>You already have an outgoing teleport request</${Hex.ERROR}>")

    val errorTeleportRequestMissing = mm("<${Hex.ERROR}>No matching teleport request was found</${Hex.ERROR}>")

    val errorTeleportRequestAmbiguous = mm("<${Hex.ERROR}>You have multiple incoming requests; specify a player</${Hex.ERROR}>")

    val errorTeleportRequestExpired = mm("<${Hex.ERROR}>That teleport request has expired</${Hex.ERROR}>")

    val errorTeleportHistoryMissing = mm("<${Hex.ERROR}>No previous location is available</${Hex.ERROR}>")

    val errorTeleportHistoryWorldUnavailable = mm("<${Hex.ERROR}>The world for your previous location is unavailable</${Hex.ERROR}>")

    val errorTeleportFailed = mm("<${Hex.ERROR}>The teleport failed</${Hex.ERROR}>")

    val errorTeleportTargetOffline = mm("<${Hex.ERROR}>That player is no longer online</${Hex.ERROR}>")

    val errorTeleportCoordinatesInvalid = mm("<${Hex.ERROR}>Coordinates must be finite numbers</${Hex.ERROR}>")

    val errorTeleportExplicitTargetRequired = mm("<${Hex.ERROR}>Specify an online destination player</${Hex.ERROR}>")

    val errorTeleportModeUnavailable = mm(
        "<${Hex.ERROR}>Your player data is not available. Reconnect, and then try again</${Hex.ERROR}>",
    )

    fun errorTeleportModeOff(name: String) = mm(
        "<${Hex.ERROR}><${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> does not allow teleports</${Hex.ERROR}>",
        Placeholder.unparsed("name", name),
    )

    private val teleportModes = listOf("request", "auto", "off")

    val teleportModeRequestDescription = mm("<${Hex.SECONDARY}>Players must ask before they teleport to you</${Hex.SECONDARY}>")

    val teleportModeAutoDescription = mm("<${Hex.SECONDARY}>Players teleport to you without asking</${Hex.SECONDARY}>")

    val teleportModeOffDescription = mm("<${Hex.SECONDARY}>Players cannot teleport to you</${Hex.SECONDARY}>")

    fun teleportMode(
        mode: String,
        description: Component,
    ) = mm(
        "<${Hex.SECONDARY}>Teleport mode: <${Hex.DYNAMIC}><mode></${Hex.DYNAMIC}>. <description>. " +
            "Change: <modes></${Hex.SECONDARY}>",
        Placeholder.unparsed("mode", mode),
        Placeholder.component("description", description),
        Placeholder.component("modes", Component.join(JoinConfiguration.spaces(), (teleportModes - mode).map(::modeButton))),
    )

    fun teleportModeChanged(
        mode: String,
        description: Component,
    ) = mm(
        "<${Hex.SUCCESS}>Teleport mode set to <${Hex.DYNAMIC}><mode></${Hex.DYNAMIC}>.</${Hex.SUCCESS}> <description>",
        Placeholder.unparsed("mode", mode),
        Placeholder.component("description", description),
    )

    private fun modeButton(mode: String) = Component
        .text("[$mode]", linkColor)
        .clickEvent(ClickEvent.runCommand("/tp mode $mode"))
        .hoverEvent(HoverEvent.showText(Component.text("Click to change")))

    val searchingForSafeLocation = mm("<${Hex.SECONDARY}><i>Searching for a safe location...</i></${Hex.SECONDARY}>")

    fun teleportRequestReceived(name: String) = mm(
        "<${Hex.WARNING}><${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> wants to teleport to you. " +
            "Use <accept> or <deny>.</${Hex.WARNING}>",
        Placeholder.unparsed("name", name),
        Placeholder.component("accept", commandButton("/tp accept", name, hover = "Click to accept")),
        Placeholder.component("deny", commandButton("/tp deny", name, hover = "Click to deny")),
    )

    fun teleportHereRequestReceived(name: String) = mm(
        "<${Hex.WARNING}><${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> wants you to teleport to them. " +
            "Use <accept> or <deny>.</${Hex.WARNING}>",
        Placeholder.unparsed("name", name),
        Placeholder.component("accept", commandButton("/tp accept", name, hover = "Click to accept")),
        Placeholder.component("deny", commandButton("/tp deny", name, hover = "Click to deny")),
    )

    fun teleportSendRequestReceived(
        name: String,
        destination: String,
    ) = mm(
        "<${Hex.WARNING}><${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> wants you to teleport to " +
            "<${Hex.DYNAMIC}><destination></${Hex.DYNAMIC}>. Use <accept> or <deny>.</${Hex.WARNING}>",
        Placeholder.unparsed("name", name),
        Placeholder.unparsed("destination", destination),
        // The console can make this request, but a command cannot have its name
        Placeholder.component("accept", commandButton("/tp accept", destination, hover = "Click to accept")),
        Placeholder.component("deny", commandButton("/tp deny", destination, hover = "Click to deny")),
    )

    /**
     * The command includes the player name, because a command without a name
     * does not work when there is more than one request.
     */
    private fun commandButton(
        command: String,
        name: String,
        hover: String,
    ) = Component
        .text(command, linkColor, TextDecoration.UNDERLINED)
        .clickEvent(ClickEvent.runCommand("$command $name"))
        .hoverEvent(HoverEvent.showText(Component.text(hover)))

    fun teleportRequestAccepted(name: String) = mm(
        "<${Hex.SUCCESS}>Teleport request from <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> accepted</${Hex.SUCCESS}>",
        Placeholder.unparsed("name", name),
    )

    fun teleportRequestDenied(name: String) = mm(
        "<${Hex.ERROR}>Teleport request from <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> denied</${Hex.ERROR}>",
        Placeholder.unparsed("name", name),
    )

    fun teleportRequestWasDenied(name: String) = mm(
        "<${Hex.ERROR}><${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> denied your teleport request</${Hex.ERROR}>",
        Placeholder.unparsed("name", name),
    )

    fun teleportRequestCancelled(name: String) = mm(
        "<${Hex.WARNING}>Teleport request to <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> cancelled</${Hex.WARNING}>",
        Placeholder.unparsed("name", name),
    )

    fun teleportRequestWasCancelled(name: String) = mm(
        "<${Hex.WARNING}><${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> cancelled their teleport request</${Hex.WARNING}>",
        Placeholder.unparsed("name", name),
    )

    fun teleportRequestExpired(name: String) = mm(
        "<${Hex.WARNING}>Teleport request from <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> expired</${Hex.WARNING}>",
        Placeholder.unparsed("name", name),
    )

    fun teleportRequestSentExpired(name: String) = mm(
        "<${Hex.WARNING}>Your teleport request to <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> expired</${Hex.WARNING}>",
        Placeholder.unparsed("name", name),
    )

    fun teleportRequestDisconnected(name: String) = mm(
        "<${Hex.WARNING}>Teleport request involving <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> was " +
            "removed because a player disconnected</${Hex.WARNING}>",
        Placeholder.unparsed("name", name),
    )

    fun teleportRequestCreated(
        name: String,
        ttl: Duration,
    ) = mm(
        "<${Hex.SUCCESS}>Teleport request to <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> created " +
            "(expires in <${Hex.DYNAMIC}><seconds></${Hex.DYNAMIC}> seconds)</${Hex.SUCCESS}>",
        Placeholder.unparsed("name", name),
        Placeholder.unparsed("seconds", ttl.inWholeSeconds.toString()),
    )

    fun teleportCompleted(name: String) = mm(
        "<${Hex.SUCCESS}>Teleported to <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}></${Hex.SUCCESS}>",
        Placeholder.unparsed("name", name),
    )

    fun teleportOperationSucceeded(
        player: String,
        target: String,
    ) = mm(
        "<${Hex.SUCCESS}>Teleported <${Hex.DYNAMIC}><player></${Hex.DYNAMIC}> to " +
            "<${Hex.DYNAMIC}><target></${Hex.DYNAMIC}></${Hex.SUCCESS}>",
        Placeholder.unparsed("player", player),
        Placeholder.unparsed("target", target),
    )

    fun teleportReceived(name: String) = mm(
        "<${Hex.SECONDARY}><${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> teleported to you</${Hex.SECONDARY}>",
        Placeholder.unparsed("name", name),
    )

    fun teleportBackCompleted(
        name: String,
        world: String,
        x: Int,
        y: Int,
        z: Int,
    ) = mm(
        "<${Hex.SUCCESS}><${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> returned to their previous location in " +
            "<${Hex.DYNAMIC}><world></${Hex.DYNAMIC}> (<${Hex.DYNAMIC}><x></${Hex.DYNAMIC}>, " +
            "<${Hex.DYNAMIC}><y></${Hex.DYNAMIC}>, <${Hex.DYNAMIC}><z></${Hex.DYNAMIC}>)</${Hex.SUCCESS}>",
        Placeholder.unparsed("name", name),
        Placeholder.unparsed("world", world),
        Placeholder.unparsed("x", x.toString()),
        Placeholder.unparsed("y", y.toString()),
        Placeholder.unparsed("z", z.toString()),
    )

    val teleportHistoryTitle = "Teleport history"

    val teleportHistoryEmpty = mm("<${Hex.SECONDARY}>You have no recent teleports</${Hex.SECONDARY}>")

    val teleportHistoryLocationHover = Component.text("Click to teleport here")

    val errorTeleportHistoryEntryMissing = mm("<${Hex.ERROR}>That teleport is not in your history</${Hex.ERROR}>")

    fun errorTeleportHistoryEntryWorldUnavailable(world: String) = mm(
        "<${Hex.ERROR}>The world <${Hex.DYNAMIC}><world></${Hex.DYNAMIC}> is unavailable</${Hex.ERROR}>",
        Placeholder.unparsed("world", world),
    )

    fun teleportHistoryItem(
        age: String,
        from: Component,
        to: Component,
    ) = mm(
        "<${Hex.SECONDARY}><${Hex.DYNAMIC}><age></${Hex.DYNAMIC}> ago: <from> → <to></${Hex.SECONDARY}>",
        Placeholder.unparsed("age", age),
        Placeholder.component("from", from),
        Placeholder.component("to", to),
    )

    fun teleportHistoryLocation(
        world: String,
        x: Int,
        y: Int,
        z: Int,
    ) = mm(
        "<${Hex.SECONDARY}>" +
            "<${Hex.DYNAMIC}><world></${Hex.DYNAMIC}> (<${Hex.DYNAMIC}><x></${Hex.DYNAMIC}>, " +
            "<${Hex.DYNAMIC}><y></${Hex.DYNAMIC}>, <${Hex.DYNAMIC}><z></${Hex.DYNAMIC}>)</${Hex.SECONDARY}>",
        Placeholder.unparsed("world", world),
        Placeholder.unparsed("x", x.toString()),
        Placeholder.unparsed("y", y.toString()),
        Placeholder.unparsed("z", z.toString()),
    )

    fun teleportedToLocation(
        world: String,
        x: Int,
        y: Int,
        z: Int,
    ) = mm(
        "<${Hex.SECONDARY}><i>⚡ Teleported to " +
            "<${Hex.DYNAMIC}><world></${Hex.DYNAMIC}> (<${Hex.DYNAMIC}><x></${Hex.DYNAMIC}>, " +
            "<${Hex.DYNAMIC}><y></${Hex.DYNAMIC}>, <${Hex.DYNAMIC}><z></${Hex.DYNAMIC}>)</i></${Hex.SECONDARY}>",
        Placeholder.unparsed("world", world),
        Placeholder.unparsed("x", x.toString()),
        Placeholder.unparsed("y", y.toString()),
        Placeholder.unparsed("z", z.toString()),
    )

    fun teleportBulkSummary(
        succeeded: Int,
        failed: Int,
    ) = mm(
        "<${Hex.SUCCESS}>Teleported <${Hex.DYNAMIC}><succeeded></${Hex.DYNAMIC}> " +
            "player(s)</${Hex.SUCCESS}><${Hex.SECONDARY}>; <${Hex.DYNAMIC}><failed></${Hex.DYNAMIC}> " +
            "failed</${Hex.SECONDARY}>",
        Placeholder.unparsed("succeeded", succeeded.toString()),
        Placeholder.unparsed("failed", failed.toString()),
    )

    fun teleportRequestsCreated(count: Int) = mm(
        "<${Hex.SUCCESS}>Teleport requests sent to <${Hex.DYNAMIC}><count></${Hex.DYNAMIC}> player(s)</${Hex.SUCCESS}>",
        Placeholder.unparsed("count", count.toString()),
    )

    fun teleportedToCoordinate(
        x: Double,
        y: Double,
        z: Double,
    ) = mm(
        "<${Hex.SECONDARY}><i>⚡ Teleported to <b>{<${Hex.DYNAMIC}><x></${Hex.DYNAMIC}>, " +
            "<${Hex.DYNAMIC}><y></${Hex.DYNAMIC}>, " +
            "<${Hex.DYNAMIC}><z></${Hex.DYNAMIC}>}</b></i></${Hex.SECONDARY}>",
        Placeholder.unparsed("x", x.toString()),
        Placeholder.unparsed("y", y.toString()),
        Placeholder.unparsed("z", z.toString()),
    )

    fun teleportedToName(name: String) = mm(
        "<${Hex.SECONDARY}><i>⚡ Teleported to <b><${Hex.DYNAMIC}><name></${Hex.DYNAMIC}></b></i></${Hex.SECONDARY}>",
        Placeholder.unparsed("name", name),
    )

    fun teleportedToCoordinate(
        x: Int,
        y: Int,
        z: Int,
    ) = mm(
        "<${Hex.SECONDARY}><i>⚡ Teleported to <b>{<${Hex.DYNAMIC}><x></${Hex.DYNAMIC}>, " +
            "<${Hex.DYNAMIC}><y></${Hex.DYNAMIC}>, " +
            "<${Hex.DYNAMIC}><z></${Hex.DYNAMIC}>}</b></i></${Hex.SECONDARY}>",
        Placeholder.unparsed("x", x.toString()),
        Placeholder.unparsed("y", y.toString()),
        Placeholder.unparsed("z", z.toString()),
    )
}
