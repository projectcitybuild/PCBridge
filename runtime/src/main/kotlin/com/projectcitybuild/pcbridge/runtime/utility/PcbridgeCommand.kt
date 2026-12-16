package com.projectcitybuild.pcbridge.runtime.utility

import com.projectcitybuild.pcbridge.platform.paper.commands.BrigadierCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.command

class PcbridgeCommand(
    subcommands: List<BrigadierCommand>,
) : BrigadierCommand {
    override val builder = command("pcbridge") {
        description = "Manages PCBridge"
        subcommands.forEach { then(it) }
    }
}
