package com.projectcitybuild.pcbridge.features.teleportation.hooks.commands

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerTeleportData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftTeleportLocationData
import com.projectcitybuild.pcbridge.features.teleportation.TeleportationPermissions
import com.projectcitybuild.pcbridge.features.teleportation.domain.data.TeleportHistoryEnd
import com.projectcitybuild.pcbridge.features.teleportation.domain.services.TeleportHistoryService
import com.projectcitybuild.pcbridge.features.teleportation.teleportationTracer
import com.projectcitybuild.pcbridge.platform.paper.commands.BrigadierCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.PaperCommandContext
import com.projectcitybuild.pcbridge.platform.paper.commands.arguments.Argument
import com.projectcitybuild.pcbridge.platform.paper.commands.command
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.executesSuspending
import com.projectcitybuild.pcbridge.platform.paper.commands.extensions.requirePlayer
import com.projectcitybuild.pcbridge.platform.paper.pagination.PageComponentBuilder
import com.projectcitybuild.pcbridge.runtime.commands.runCommandTracedSafely
import com.projectcitybuild.pcbridge.runtime.remoteconfig.RemoteConfig
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.event.HoverEvent
import org.bukkit.plugin.Plugin
import java.time.Clock
import java.time.Duration
import java.time.Instant
import kotlin.math.floor

class TeleportHistoryCommand(
    private val plugin: Plugin,
    private val history: TeleportHistoryService,
    private val remoteConfig: RemoteConfig,
    private val go: TeleportHistoryGoCommand,
    private val clock: Clock = Clock.systemUTC(),
) : BrigadierCommand {
    private val pageArgument = Argument.integer("page", min = 1)

    override val builder = command("history") {
        description = "Lists your recent teleports"
        requiresPermission(TeleportationPermissions.HISTORY)
        argument(pageArgument) {
            executesSuspending(plugin, ::execute)
        }
        executesSuspending(plugin, ::execute)
        then(go)
    }

    private suspend fun execute(context: PaperCommandContext) = context.runCommandTracedSafely(teleportationTracer) {
        val player = context.source.requirePlayer()
        val page = pageArgument.getOptional(context) ?: 1
        val teleports = history.page(
            player = player,
            page = page,
            size = remoteConfig.latest.config.warps.itemsPerPage,
        )
        if (teleports.data.isEmpty()) {
            player.sendMessage(
                if (page == 1) l10n.teleportation.teleportHistoryEmpty else l10n.pagination.errorPageNotFound,
            )
            return@runCommandTracedSafely
        }
        val now = clock.instant()
        player.sendMessage(
            PageComponentBuilder().buildWithComponents(
                title = l10n.teleportation.teleportHistoryTitle,
                items = teleports.data,
                pageNumber = teleports.currentPage,
                totalPages = teleports.totalPages,
                pageCommand = { index -> "/tp history $index" },
                itemDecorator = { teleport ->
                    l10n.teleportation.teleportHistoryItem(
                        age = age(Instant.parse(teleport.teleportedAt), now),
                        from = teleport.link(TeleportHistoryEnd.FROM, teleport.from),
                        to = teleport.link(TeleportHistoryEnd.TO, teleport.to),
                    )
                },
            ),
        )
    }

    private fun MinecraftPlayerTeleportData.link(
        end: TeleportHistoryEnd,
        location: MinecraftTeleportLocationData,
    ): Component = l10n.teleportation
        .teleportHistoryLocation(
            world = location.worldName,
            x = floor(location.x).toInt(),
            y = floor(location.y).toInt(),
            z = floor(location.z).toInt(),
        ).clickEvent(ClickEvent.runCommand("/tp history go $id ${end.commandName}"))
        .hoverEvent(HoverEvent.showText(l10n.teleportation.teleportHistoryLocationHover))

    private fun age(
        time: Instant,
        now: Instant,
    ): String {
        val age = Duration.between(time, now)
        return when {
            age.toDays() > 0 -> "${age.toDays()}d"
            age.toHours() > 0 -> "${age.toHours()}h"
            age.toMinutes() > 0 -> "${age.toMinutes()}m"
            else -> "${age.seconds.coerceAtLeast(0)}s"
        }
    }
}
