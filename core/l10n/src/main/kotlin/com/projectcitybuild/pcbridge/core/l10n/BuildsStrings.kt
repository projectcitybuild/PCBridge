package com.projectcitybuild.pcbridge.core.l10n

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.event.HoverEvent
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder

class BuildsStrings internal constructor() {
    val errorNoBuildsFound = mm("<${Hex.SECONDARY}>No builds found</${Hex.SECONDARY}>")

    fun buildCreated(name: String) = mm(
        "<${Hex.SUCCESS}><${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> created</${Hex.SUCCESS}>",
        Placeholder.unparsed("name", name),
    )

    fun buildDeleted(name: String) = mm(
        "<${Hex.SUCCESS}><${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> deleted</${Hex.SUCCESS}>",
        Placeholder.unparsed("name", name),
    )

    fun buildMoved(name: String) = mm(
        "<${Hex.SUCCESS}><${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> moved to your location</${Hex.SUCCESS}>",
        Placeholder.unparsed("name", name),
    )

    val buildUpdated = mm("<${Hex.SUCCESS}>Build updated</${Hex.SUCCESS}>")

    fun buildVoteRecorded(name: String) = mm(
        "<${Hex.SUCCESS}>You voted for <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}></${Hex.SUCCESS}>",
        Placeholder.unparsed("name", name),
    )

    fun buildVoteRemoved(name: String) = mm(
        "<${Hex.SECONDARY}>You removed your vote for <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}></${Hex.SECONDARY}>",
        Placeholder.unparsed("name", name),
    )

    fun buildCreatedAnnouncement(
        playerName: String,
        buildName: String,
    ) = mm(
        "<${Hex.SECONDARY}>[<${Hex.LINK}>✎</${Hex.LINK}>] " +
            "<${Hex.DYNAMIC}><player></${Hex.DYNAMIC}> created build \"<build>\"</${Hex.SECONDARY}>",
        Placeholder.unparsed("player", playerName),
        Placeholder.component("build", clickableBuildName(buildName)),
    )

    fun buildVoteAnnouncement(
        playerName: String,
        buildName: String,
    ) = mm(
        "<${Hex.SECONDARY}>[<${Hex.LINK}>❤</${Hex.LINK}>] " +
            "<${Hex.DYNAMIC}><player></${Hex.DYNAMIC}> voted for build \"<build>\"</${Hex.SECONDARY}>",
        Placeholder.unparsed("player", playerName),
        Placeholder.component("build", clickableBuildName(buildName)),
    )

    val buildListTitle = "Build List"

    fun buildListItem(
        id: Int,
        name: String,
        votes: Int,
    ) = mm(
        "<${Hex.SECONDARY}>#<${Hex.DYNAMIC}><id></${Hex.DYNAMIC}> " +
            "\"<${Hex.DYNAMIC}><name></${Hex.DYNAMIC}>\" (<${Hex.DYNAMIC}><votes></${Hex.DYNAMIC}> " +
            "votes)</${Hex.SECONDARY}>",
        Placeholder.unparsed("id", id.toString()),
        Placeholder.unparsed("name", name),
        Placeholder.unparsed("votes", votes.toString()),
    )

    val clickBuildFieldToEdit = Component.text("Click a field to edit:", secondaryColor)

    fun buildCreatedBy(owner: String) = mm(
        "<${Hex.SECONDARY}>Created by <${Hex.DYNAMIC}><owner></${Hex.DYNAMIC}></${Hex.SECONDARY}>",
        Placeholder.unparsed("owner", owner),
    )

    fun buildTeleportedTo(name: String) = mm(
        "<${Hex.SECONDARY}>Teleported to <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}></${Hex.SECONDARY}>",
        Placeholder.unparsed("name", name),
    )

    fun buildDescription(description: Component) = mm(
        "<${Hex.SECONDARY}>---<newline><description></${Hex.SECONDARY}>",
        Placeholder.component("description", description),
    )

    fun buildLore(lore: Component) = mm(
        "<${Hex.SECONDARY}>---<newline><italic><lore></italic></${Hex.SECONDARY}>",
        Placeholder.component("lore", lore),
    )

    private fun clickableBuildName(name: String) = Component
        .text(name, dynamicColor)
        .decorate(TextDecoration.UNDERLINED)
        .clickEvent(ClickEvent.runCommand("/build $name"))
        .hoverEvent(HoverEvent.showText(Component.text("Click to teleport")))
}
