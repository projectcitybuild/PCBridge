package com.projectcitybuild.pcbridge.core.l10n

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder

class WorldsStrings internal constructor() {
    val worldsCommandDescription = "Manages world settings"
    val borderCommandDescription = "Sets and enforces a world's border"
    val borderSetCommandDescription = "Sets a square, circle, or rectangle border with an optional center"
    val borderFillCommandDescription = "Generates missing chunks inside the world border"
    val borderClearCommandDescription = "Clears the world's border"

    val borderNotConfigured = mm("<${Hex.ERROR}>No world border is configured for this world.</${Hex.ERROR}>")
    val borderCleared = mm("<${Hex.SUCCESS}>World border cleared.</${Hex.SUCCESS}>")
    val borderReached = mm("<${Hex.ERROR}>You have reached the world border.</${Hex.ERROR}>")

    fun borderStatus(
        shape: String,
        centerX: Double,
        centerZ: Double,
        radius: Double,
    ) = mm(
        "<${Hex.SECONDARY}>World border: <${Hex.DYNAMIC}><shape></${Hex.DYNAMIC}>, center " +
            "<${Hex.DYNAMIC}><x></${Hex.DYNAMIC}>, <${Hex.DYNAMIC}><z></${Hex.DYNAMIC}>; " +
            "radius <${Hex.DYNAMIC}><radius></${Hex.DYNAMIC}> blocks.</${Hex.SECONDARY}>",
        Placeholder.unparsed("shape", shape),
        Placeholder.unparsed("x", centerX.toString()),
        Placeholder.unparsed("z", centerZ.toString()),
        Placeholder.unparsed("radius", radius.toString()),
    )

    fun rectangleBorderStatus(
        centerX: Double,
        centerZ: Double,
        width: Double,
        depth: Double,
    ) = mm(
        "<${Hex.SECONDARY}>World border: rectangle, center <${Hex.DYNAMIC}><x></${Hex.DYNAMIC}>, " +
            "<${Hex.DYNAMIC}><z></${Hex.DYNAMIC}>; " +
            "width <${Hex.DYNAMIC}><width></${Hex.DYNAMIC}>, depth <${Hex.DYNAMIC}><depth></${Hex.DYNAMIC}> blocks.</${Hex.SECONDARY}>",
        Placeholder.unparsed("x", centerX.toString()),
        Placeholder.unparsed("z", centerZ.toString()),
        Placeholder.unparsed("width", width.toString()),
        Placeholder.unparsed("depth", depth.toString()),
    )

    fun invalidBorder(reason: String?) = mm(
        "<${Hex.ERROR}>Invalid world border: <${Hex.DYNAMIC}><reason></${Hex.DYNAMIC}></${Hex.ERROR}>",
        Placeholder.unparsed("reason", reason ?: "unknown reason"),
    )

    fun borderSet(
        shape: String,
        centerX: Double,
        centerZ: Double,
        radius: Double,
    ) = mm(
        "<${Hex.SUCCESS}>World border set: <${Hex.DYNAMIC}><shape></${Hex.DYNAMIC}>, center " +
            "<${Hex.DYNAMIC}><x></${Hex.DYNAMIC}>, <${Hex.DYNAMIC}><z></${Hex.DYNAMIC}>; " +
            "radius <${Hex.DYNAMIC}><radius></${Hex.DYNAMIC}> blocks.</${Hex.SUCCESS}>",
        Placeholder.unparsed("shape", shape),
        Placeholder.unparsed("x", centerX.toString()),
        Placeholder.unparsed("z", centerZ.toString()),
        Placeholder.unparsed("radius", radius.toString()),
    )

    fun rectangleBorderSet(
        centerX: Double,
        centerZ: Double,
        width: Double,
        depth: Double,
    ) = mm(
        "<${Hex.SUCCESS}>World border set: rectangle, center " +
            "<${Hex.DYNAMIC}><x></${Hex.DYNAMIC}>, <${Hex.DYNAMIC}><z></${Hex.DYNAMIC}>; " +
            "width <${Hex.DYNAMIC}><width></${Hex.DYNAMIC}>, depth <${Hex.DYNAMIC}><depth></${Hex.DYNAMIC}> blocks.</${Hex.SUCCESS}>",
        Placeholder.unparsed("x", centerX.toString()),
        Placeholder.unparsed("z", centerZ.toString()),
        Placeholder.unparsed("width", width.toString()),
        Placeholder.unparsed("depth", depth.toString()),
    )

    fun borderRelocationFailures(count: Int) = mm(
        "<${Hex.WARNING}>World border was committed, but relocation failed for " +
            "<${Hex.DYNAMIC}><count></${Hex.DYNAMIC}> player(s). See server logs.</${Hex.WARNING}>",
        Placeholder.unparsed("count", count.toString()),
    )

    val fillRequiresBorder = mm("<${Hex.ERROR}>Set a world border before filling chunks.</${Hex.ERROR}>")

    fun fillLargeWarning(chunkCountUpperBound: Long) = mm(
        "<${Hex.WARNING}>This is a large fill (up to <${Hex.DYNAMIC}><count></${Hex.DYNAMIC}> chunks) and may take a long time. " +
            "Click <click:run_command:'/worlds border fill confirm'>" +
            "<hover:show_text:'Click to confirm the fill'><${Hex.LINK}><underlined>" +
            "/worlds border fill confirm</underlined></${Hex.LINK}></hover></click> to continue.</${Hex.WARNING}>",
        Placeholder.unparsed("count", chunkCountUpperBound.toString()),
    )

    fun fillPreview(
        chunkCountUpperBound: Long,
        worldName: String,
    ) = mm(
        "<${Hex.WARNING}>Fill preview: up to <${Hex.DYNAMIC}><count></${Hex.DYNAMIC}> chunks may " +
            "be checked in <${Hex.DYNAMIC}><world></${Hex.DYNAMIC}>. " +
            "Only missing chunks will be generated. Click " +
            "<click:run_command:'/worlds border fill confirm'>" +
            "<hover:show_text:'Click to confirm the fill'><${Hex.LINK}><underlined>" +
            "/worlds border fill confirm</underlined></${Hex.LINK}></hover></click> within 60 seconds to continue.</${Hex.WARNING}>",
        Placeholder.unparsed("count", chunkCountUpperBound.toString()),
        Placeholder.unparsed("world", worldName),
    )

    val fillPreviewMissing = mm("<${Hex.ERROR}>There is no active fill preview. Run /worlds border fill first.</${Hex.ERROR}>")

    val fillWrongWorld = mm("<${Hex.ERROR}>You must confirm the fill in the world where it was previewed.</${Hex.ERROR}>")

    val fillBorderChanged = mm(
        "<${Hex.ERROR}>The world border changed. Run /worlds border fill again to preview the updated area.</${Hex.ERROR}>",
    )

    val fillAlreadyRunning = mm("<${Hex.ERROR}>A world border fill is already running for this world.</${Hex.ERROR}>")

    val fillStarted = mm("<${Hex.WARNING}>Starting world border fill...</${Hex.WARNING}>")

    val fillStoppedBorderChanged = mm("<${Hex.ERROR}>World border changed during fill; the operation was stopped.</${Hex.ERROR}>")

    fun fillProgress(
        checked: Long,
        chunkCountUpperBound: Long,
        generated: Long,
    ) = mm(
        "<${Hex.WARNING}>World border fill progress: checked " +
            "<${Hex.DYNAMIC}><checked></${Hex.DYNAMIC}> of up to " +
            "<${Hex.DYNAMIC}><total></${Hex.DYNAMIC}> chunks; " +
            "generated <${Hex.DYNAMIC}><generated></${Hex.DYNAMIC}>.</${Hex.WARNING}>",
        Placeholder.unparsed("checked", checked.toString()),
        Placeholder.unparsed("total", chunkCountUpperBound.toString()),
        Placeholder.unparsed("generated", generated.toString()),
    )

    fun fillComplete(
        checked: Long,
        chunkCountUpperBound: Long,
        generated: Long,
    ) = mm(
        "<${Hex.SUCCESS}>World border fill complete: checked <${Hex.DYNAMIC}><checked></${Hex.DYNAMIC}> chunks " +
            "(up to <${Hex.DYNAMIC}><total></${Hex.DYNAMIC}> in the border); generated " +
            "<${Hex.DYNAMIC}><generated></${Hex.DYNAMIC}>.</${Hex.SUCCESS}>",
        Placeholder.unparsed("checked", checked.toString()),
        Placeholder.unparsed("total", chunkCountUpperBound.toString()),
        Placeholder.unparsed("generated", generated.toString()),
    )

    fun fillStatus(
        checked: Long,
        chunkCountUpperBound: Long,
        generated: Long,
        status: String,
    ) = mm(
        "<${Hex.WARNING}>World border fill <${Hex.DYNAMIC}><status></${Hex.DYNAMIC}>: checked " +
            "<${Hex.DYNAMIC}><checked></${Hex.DYNAMIC}> of up to " +
            "<${Hex.DYNAMIC}><total></${Hex.DYNAMIC}> chunks; generated <${Hex.DYNAMIC}><generated></${Hex.DYNAMIC}>.</${Hex.WARNING}>",
        Placeholder.unparsed("status", status),
        Placeholder.unparsed("checked", checked.toString()),
        Placeholder.unparsed("total", chunkCountUpperBound.toString()),
        Placeholder.unparsed("generated", generated.toString()),
    )

    fun fillCancelled(
        checked: Long,
        chunkCountUpperBound: Long,
        generated: Long,
    ) = mm(
        "<${Hex.WARNING}>World border fill cancelled: checked <${Hex.DYNAMIC}><checked></${Hex.DYNAMIC}> of up to " +
            "<${Hex.DYNAMIC}><total></${Hex.DYNAMIC}> chunks; generated <${Hex.DYNAMIC}><generated></${Hex.DYNAMIC}>.</${Hex.WARNING}>",
        Placeholder.unparsed("checked", checked.toString()),
        Placeholder.unparsed("total", chunkCountUpperBound.toString()),
        Placeholder.unparsed("generated", generated.toString()),
    )

    val fillFailed = mm("<${Hex.ERROR}>World border fill failed. See the server log for details.</${Hex.ERROR}>")
    val fillNoActiveJob = mm("<${Hex.ERROR}>There is no world border fill running in this world.</${Hex.ERROR}>")
    val fillCancelRequested = mm("<${Hex.WARNING}>World border fill cancellation requested.</${Hex.WARNING}>")

    fun fillResumed(
        checked: Long,
        chunkCountUpperBound: Long,
        generated: Long,
    ) = mm(
        "<${Hex.WARNING}>PCBridge was updated. World border fill continues: checked " +
            "<${Hex.DYNAMIC}><checked></${Hex.DYNAMIC}> of up to " +
            "<${Hex.DYNAMIC}><total></${Hex.DYNAMIC}> chunks; " +
            "generated <${Hex.DYNAMIC}><generated></${Hex.DYNAMIC}>.</${Hex.WARNING}>",
        Placeholder.unparsed("checked", checked.toString()),
        Placeholder.unparsed("total", chunkCountUpperBound.toString()),
        Placeholder.unparsed("generated", generated.toString()),
    )
}
