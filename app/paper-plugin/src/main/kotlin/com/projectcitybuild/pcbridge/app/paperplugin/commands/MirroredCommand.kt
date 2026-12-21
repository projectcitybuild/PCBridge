package com.projectcitybuild.pcbridge.app.paperplugin.commands

import com.mojang.brigadier.tree.LiteralCommandNode
import io.papermc.paper.command.brigadier.CommandSourceStack

/**
 * A root command that the loader registers with Paper.
 */
class MirroredCommand(
    val node: LiteralCommandNode<CommandSourceStack>,
    val description: String?,
)
