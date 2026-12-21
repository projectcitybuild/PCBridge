package com.projectcitybuild.pcbridge.app.engineapi

import com.mojang.brigadier.tree.LiteralCommandNode
import io.papermc.paper.command.brigadier.CommandSourceStack

/**
 * A root command of an engine.
 */
class EngineCommand(
    val node: LiteralCommandNode<CommandSourceStack>,
    val description: String?,
)
