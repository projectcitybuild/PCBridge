package com.projectcitybuild.pcbridge.features.pim.hooks.listener

import com.projectcitybuild.pcbridge.features.pim.domain.services.OpElevationService
import com.projectcitybuild.pcbridge.runtime.lifecycle.LateAuthorizationAction
import com.projectcitybuild.pcbridge.runtime.lifecycle.OnlinePlayerResumeAction
import org.bukkit.entity.Player

/**
 * Schedules the end of the OP elevation of each online player after a hot
 * reload, as when the player joins. Without this, the OP status of a player
 * does not end until the player joins again.
 *
 * It also gives the OP status to a player who had no session when they joined.
 */
class OpElevationResumeAction(
    private val opElevationService: OpElevationService,
) : OnlinePlayerResumeAction,
    LateAuthorizationAction {
    override suspend fun resume(player: Player) = opElevationService.handleJoin(player)

    override suspend fun onLateAuthorization(player: Player) = opElevationService.handleJoin(player)
}
