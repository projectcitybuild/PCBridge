package com.projectcitybuild.pcbridge.features.builds.hooks.commands

import com.projectcitybuild.pcbridge.core.l10n.checkNotNullLocalized
import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftBuildData
import com.projectcitybuild.pcbridge.features.builds.BuildsPermissions
import com.projectcitybuild.pcbridge.features.builds.buildsTracer
import com.projectcitybuild.pcbridge.features.builds.domain.repositories.BuildRepository
import com.projectcitybuild.pcbridge.platform.paper.commands.BrigadierCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.CommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.paper.commands.PaperCommandContext
import com.projectcitybuild.pcbridge.platform.paper.commands.PluginCommandTaskExecutor
import com.projectcitybuild.pcbridge.platform.paper.commands.arguments.Argument
import com.projectcitybuild.pcbridge.platform.paper.commands.command
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.executesSuspending
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.requirePlayer
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.suggestsSuspending
import com.projectcitybuild.pcbridge.runtime.commands.runCommandTracedSafely
import com.projectcitybuild.pcbridge.runtime.teleportation.PlayerTeleporter
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.MiniMessage
import net.kyori.adventure.title.Title
import org.bukkit.Location
import org.bukkit.Server
import org.bukkit.World
import org.bukkit.event.player.PlayerTeleportEvent
import org.bukkit.plugin.Plugin

class BuildCommand(
    private val plugin: Plugin,
    private val buildNameSuggester: BuildNameSuggester,
    private val buildRepository: BuildRepository,
    private val server: Server,
    private val playerTeleporter: PlayerTeleporter,
    private val taskExecutor: CommandTaskExecutor = PluginCommandTaskExecutor(plugin),
) : BrigadierCommand {
    override val builder = command("build") {
        description = "Teleports to a build"
        requiresPermission(BuildsPermissions.TELEPORT)
        argument(Argument.greedyString("name")) {
            suggestsSuspending(plugin, buildNameSuggester::suggest)
            executesSuspending(taskExecutor, ::execute)
        }
    }

    private suspend fun execute(context: PaperCommandContext) = context.runCommandTracedSafely(buildsTracer) {
        val player = context.source.requirePlayer()
        val name = Argument.greedyString("name").get(context)

        val build = buildRepository.get(name = name)
        checkNotNull(build) { "Build not found" }

        val world = server.getWorld(build.world)
        checkNotNullLocalized(world) {
            l10n.errors.errorWorldNotFound(build.world)
        }

        playerTeleporter.move(
            player,
            destination = build.toLocation(world),
            cause = PlayerTeleportEvent.TeleportCause.COMMAND,
            options =
                PlayerTeleporter.TeleportOptions(
                    preloadDestinationChunk = true,
                ),
        )
        val owner = build.player?.alias

        player.showTitle(
            Title.title(
                Component.text(build.name),
                if (owner.isNullOrEmpty()) Component.empty() else l10n.builds.buildCreatedBy(owner),
            ),
        )
        context.source.sender.sendMessage(l10n.builds.buildTeleportedTo(name))

        val description = build.description
        if (!description.isNullOrEmpty()) {
            player.sendMessage(
                l10n.builds.buildDescription(MiniMessage.miniMessage().deserialize(description)),
            )
        }
        val lore = build.lore
        if (!lore.isNullOrEmpty()) {
            player.sendMessage(l10n.builds.buildLore(MiniMessage.miniMessage().deserialize(lore)))
        }
    }
}

// TODO: reuse
private fun MinecraftBuildData.toLocation(world: World) = Location(world, x, y, z, yaw.toFloat(), pitch.toFloat())
