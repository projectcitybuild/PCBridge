package com.projectcitybuild.pcbridge.core.l10n

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import org.bukkit.Location

class SpawnsStrings internal constructor() {
    val errorHubWorldNotFound = mm("<${Hex.ERROR}>Could not find hub world</${Hex.ERROR}>")

    val errorHubNotSet = mm("<${Hex.ERROR}>Hub world not set</${Hex.ERROR}>")

    fun spawnSet(location: Location) = mm(
        "<${Hex.SUCCESS}>World spawn set to <${Hex.SECONDARY}>" +
            "{<${Hex.DYNAMIC}><x></${Hex.DYNAMIC}>, <${Hex.DYNAMIC}><y></${Hex.DYNAMIC}>, <${Hex.DYNAMIC}><z></${Hex.DYNAMIC}>} " +
            "pitch=<${Hex.DYNAMIC}><pitch></${Hex.DYNAMIC}> yaw=<${Hex.DYNAMIC}><yaw></${Hex.DYNAMIC}>" +
            "</${Hex.SECONDARY}></${Hex.SUCCESS}>",
        Placeholder.unparsed("x", location.x.toString()),
        Placeholder.unparsed("y", location.y.toString()),
        Placeholder.unparsed("z", location.z.toString()),
        Placeholder.unparsed("pitch", location.pitch.toString()),
        Placeholder.unparsed("yaw", location.yaw.toString()),
    )

    val teleportedToSpawn = mm("<${Hex.SECONDARY}><i>⚡ Teleported to spawn</i></${Hex.SECONDARY}>")

    val teleportedToHub = mm("<${Hex.SECONDARY}><i>⚡ Teleported to hub</i></${Hex.SECONDARY}>")
}
