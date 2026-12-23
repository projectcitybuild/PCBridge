package com.projectcitybuild.pcbridge.core.l10n

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder

class HomesStrings internal constructor() {
    val homesCannotCreate = mm("<${Hex.ERROR}>You cannot create a home</${Hex.ERROR}>")

    fun homesLimit(
        current: Int,
        max: Int,
    ) = mm(
        "You currently have <${Hex.DYNAMIC}><current></${Hex.DYNAMIC}> of <${Hex.DYNAMIC}><max></${Hex.DYNAMIC}> homes",
        Placeholder.unparsed("current", current.toString()),
        Placeholder.unparsed("max", max.toString()),
    )

    fun homesLimitRoles(roles: List<Pair<String, Int>>): Component {
        var roleLines: Component = Component.empty()
        roles.forEachIndexed { index, (role, homes) ->
            if (index > 0) roleLines = roleLines.append(Component.text(", "))
            roleLines =
                roleLines.append(
                    mm(
                        "<newline><${Hex.SECONDARY}><${Hex.DYNAMIC}><role></${Hex.DYNAMIC}>: " +
                            "<${Hex.DYNAMIC}>+<homes></${Hex.DYNAMIC}> homes</${Hex.SECONDARY}>",
                        Placeholder.unparsed("role", role),
                        Placeholder.unparsed("homes", homes.toString()),
                    ),
                )
        }
        return mm(
            "<${Hex.SECONDARY}>The following roles grant you homes:</${Hex.SECONDARY}> <roles>",
            Placeholder.component("roles", roleLines),
        )
    }

    val homesLimitDivider = mm("<${Hex.SECONDARY}>---</${Hex.SECONDARY}>")

    val homesListTitle = "Your Homes"

    fun homesListItem(
        name: String,
        world: String,
        x: Int,
        y: Int,
        z: Int,
    ) = mm(
        "<${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> <${Hex.SECONDARY}>(<${Hex.DYNAMIC}><world></${Hex.DYNAMIC}>: " +
            "<${Hex.DYNAMIC}><x></${Hex.DYNAMIC}>, <${Hex.DYNAMIC}><y></${Hex.DYNAMIC}>, " +
            "<${Hex.DYNAMIC}><z></${Hex.DYNAMIC}>)</${Hex.SECONDARY}>",
        Placeholder.unparsed("name", name),
        Placeholder.unparsed("world", world),
        Placeholder.unparsed("x", x.toString()),
        Placeholder.unparsed("y", y.toString()),
        Placeholder.unparsed("z", z.toString()),
    )

    val errorRenameHomeNotFound = mm("<${Hex.ERROR}>Error: Home not found</${Hex.ERROR}>")

    val renameHomeDialogTitle = Component.text("Rename Home")

    val homeIdInputLabel = Component.text("Home ID")

    val renameHomeButtonHover = Component.text("Click to rename the home")

    fun errorHomeNotFound(name: String) = mm(
        "<${Hex.ERROR}>Could not find home <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}></${Hex.ERROR}>",
        Placeholder.unparsed("name", name),
    )

    fun homeCreated(name: String) = mm(
        "<${Hex.SUCCESS}><${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> created</${Hex.SUCCESS}>",
        Placeholder.unparsed("name", name),
    )

    fun homeDeleted(name: String) = mm(
        "<${Hex.SUCCESS}><${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> deleted</${Hex.SUCCESS}>",
        Placeholder.unparsed("name", name),
    )

    fun homeMoved(name: String) = mm(
        "<${Hex.SUCCESS}><${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> moved to your location</${Hex.SUCCESS}>",
        Placeholder.unparsed("name", name),
    )

    fun homeRenamed(newName: String) = mm(
        "<${Hex.SUCCESS}>Home renamed to <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}></${Hex.SUCCESS}>",
        Placeholder.unparsed("name", newName),
    )

    val noHomesFound = mm("<${Hex.SECONDARY}>No homes found</${Hex.SECONDARY}>")
}
