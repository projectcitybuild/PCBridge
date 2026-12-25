package com.projectcitybuild.pcbridge.features.teleportation.domain.services

import com.github.shynixn.mccoroutine.bukkit.minecraftDispatcher
import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.observability.logging.logSync
import com.projectcitybuild.pcbridge.core.validation.ValidationError
import com.projectcitybuild.pcbridge.core.validation.ValidationResult
import com.projectcitybuild.pcbridge.core.validation.errors
import com.projectcitybuild.pcbridge.features.teleportation.domain.data.TeleportFlags
import com.projectcitybuild.pcbridge.features.teleportation.domain.data.TeleportRequest
import com.projectcitybuild.pcbridge.features.teleportation.domain.repositories.TeleportModeRepository
import com.projectcitybuild.pcbridge.features.teleportation.domain.storage.TeleportHistoryStorage
import com.projectcitybuild.pcbridge.features.teleportation.domain.validation.TeleportValidationError
import com.projectcitybuild.pcbridge.features.teleportation.domain.validation.TeleportValidator
import com.projectcitybuild.pcbridge.platform.paper.cooldowns.Cooldown
import com.projectcitybuild.pcbridge.platform.paper.scheduling.SpigotTimer
import com.projectcitybuild.pcbridge.platform.paper.teleportation.PlayerTeleporter
import com.projectcitybuild.pcbridge.platform.paper.teleportation.exceptions.SafeDestinationNotFoundException
import com.projectcitybuild.pcbridge.platform.paper.teleportation.exceptions.TeleportFailedException
import com.projectcitybuild.pcbridge.platform.paper.teleportation.isTeleportHazard
import com.projectcitybuild.pcbridge.runtime.state.data.TeleportMode
import kotlinx.coroutines.withContext
import net.kyori.adventure.text.Component
import org.bukkit.FluidCollisionMode
import org.bukkit.Location
import org.bukkit.Server
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause
import org.bukkit.plugin.java.JavaPlugin
import java.time.Duration
import java.time.Instant
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.hypot
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toKotlinDuration

private const val MAX_JUMP_DISTANCE = 256

class TeleportService(
    private val plugin: JavaPlugin,
    private val server: Server,
    private val playerTeleporter: PlayerTeleporter,
    private val historyStorage: TeleportHistoryStorage,
    private val validator: TeleportValidator,
    private val requestService: TeleportRequestService,
    private val timer: SpigotTimer,
    private val cooldown: Cooldown,
    private val findRandomLocation: FindRandomLocation,
    private val teleportModes: TeleportModeRepository,
) {
    suspend fun to(
        requester: Player,
        target: Player,
        flags: TeleportFlags = TeleportFlags(),
    ) {
        if (!validate(requester, validator.to(requester, target, flags))) {
            return
        }
        if (!flags.force) {
            when (teleportModes.get(target.uniqueId)) {
                TeleportMode.REQUEST -> {
                    createRequest(
                        requester = requester,
                        target = target,
                        silent = flags.silent,
                    )
                    return
                }
                TeleportMode.OFF -> {
                    requester.sendMessage(l10n.teleportation.errorTeleportModeOff(target.name))
                    return
                }
                TeleportMode.AUTO -> Unit
            }
        }
        val moved = move(
            player = requester,
            destination = target.location.clone(),
            recipient = target,
            silent = flags.silent,
        )
        if (moved) {
            requester.sendMessage(l10n.teleportation.teleportCompleted(target.name))
        }
    }

    suspend fun accept(
        target: Player,
        requesterId: UUID?,
    ) {
        val result = requestService.takeIncoming(
            targetId = target.uniqueId,
            requesterId = requesterId,
        )
        when (result) {
            TeleportRequestService.TakeResult.Ambiguous -> {
                target.sendMessage(l10n.teleportation.errorTeleportRequestAmbiguous)
            }
            TeleportRequestService.TakeResult.Missing -> {
                target.sendMessage(l10n.teleportation.errorTeleportRequestMissing)
            }
            TeleportRequestService.TakeResult.Expired -> {
                target.sendMessage(l10n.teleportation.errorTeleportRequestExpired)
            }
            is TeleportRequestService.TakeResult.Taken -> {
                val request = result.request
                val requester = requesterOf(request)
                val (playerToMove, destinationPlayer) = when (request.direction) {
                    TeleportRequest.Direction.TO -> requester as? Player to target
                    TeleportRequest.Direction.HERE -> target to requester as? Player
                    TeleportRequest.Direction.SEND -> target to request.destinationId?.let(server::getPlayer)
                }
                if (playerToMove?.isOnline != true || destinationPlayer?.isOnline != true) {
                    target.sendMessage(l10n.teleportation.errorTeleportTargetOffline)
                    requester?.sendMessage(l10n.teleportation.errorTeleportTargetOffline)
                    return
                }

                val moved = move(
                    player = playerToMove,
                    destination = destinationPlayer.location.clone(),
                    recipient = destinationPlayer,
                    silent = request.silent,
                    failureRecipients = listOfNotNull(target, requester),
                )
                if (moved) {
                    target.sendMessage(
                        l10n.teleportation.teleportRequestAccepted(request.requesterName),
                    )
                    requester?.sendMessage(
                        if (request.direction == TeleportRequest.Direction.TO) {
                            l10n.teleportation.teleportCompleted(target.name)
                        } else {
                            l10n.teleportation.teleportOperationSucceeded(
                                playerToMove.name,
                                destinationPlayer.name,
                            )
                        },
                    )
                }
            }
        }
    }

    fun deny(
        target: Player,
        requesterId: UUID?,
    ) {
        val result = requestService.takeIncoming(
            targetId = target.uniqueId,
            requesterId = requesterId,
        )
        when (result) {
            TeleportRequestService.TakeResult.Ambiguous -> {
                target.sendMessage(l10n.teleportation.errorTeleportRequestAmbiguous)
            }
            TeleportRequestService.TakeResult.Missing -> {
                target.sendMessage(l10n.teleportation.errorTeleportRequestMissing)
            }
            TeleportRequestService.TakeResult.Expired -> {
                target.sendMessage(l10n.teleportation.errorTeleportRequestExpired)
            }
            is TeleportRequestService.TakeResult.Taken -> {
                val request = result.request
                target.sendMessage(
                    l10n.teleportation.teleportRequestDenied(request.requesterName),
                )
                requesterOf(request)?.sendMessage(
                    l10n.teleportation.teleportRequestWasDenied(target.name),
                )
            }
        }
    }

    fun cancel(requester: Player) {
        cancel(requester, targetId = null)
    }

    fun cancel(
        requester: Player,
        targetId: UUID?,
    ) {
        val requests = requestService.cancel(requester.uniqueId, targetId)
        if (requests.isEmpty()) {
            requester.sendMessage(l10n.teleportation.errorTeleportRequestMissing)
            return
        }
        requests.forEach { request ->
            requester.sendMessage(
                l10n.teleportation.teleportRequestCancelled(request.targetName),
            )
            server.getPlayer(request.targetId)?.sendMessage(
                l10n.teleportation.teleportRequestWasCancelled(requester.name),
            )
        }
    }

    suspend fun here(
        operator: Player,
        target: Player,
        flags: TeleportFlags = TeleportFlags(),
    ) {
        if (!validate(operator, validator.here(operator, target, flags))) {
            return
        }
        if (!flags.force) {
            createRequest(
                requester = operator,
                target = target,
                silent = flags.silent,
                direction = TeleportRequest.Direction.HERE,
            )
            return
        }
        val moved = move(
            player = target,
            destination = operator.location.clone(),
            recipient = operator,
            silent = flags.silent,
            failureRecipients = listOf(target, operator),
        )
        if (moved) {
            operator.sendMessage(l10n.teleportation.teleportOperationSucceeded(target.name, operator.name))
        }
    }

    // The modes "request" and "auto" both make a request here. Mode "auto" lets
    // players come to the target, but it does not let them move the target.
    //
    // TODO: Only for the legacy /tphere command. Ideally this should be removed in the future.
    fun requestHere(
        requester: Player,
        target: Player,
    ) {
        if (!validate(requester, validator.requestHere(requester, target))) return

        if (teleportModes.get(target.uniqueId) == TeleportMode.OFF) {
            requester.sendMessage(l10n.teleportation.errorTeleportModeOff(target.name))
            return
        }

        createRequest(
            requester,
            target,
            silent = false,
            direction = TeleportRequest.Direction.HERE,
        )
    }

    suspend fun send(
        operator: CommandSender,
        player: Player,
        target: Player,
        flags: TeleportFlags = TeleportFlags(),
    ) {
        if (!validate(operator, validator.send(operator, player, target, flags))) {
            return
        }
        if (!flags.force) {
            if (operator is Player && operator.uniqueId == target.uniqueId) {
                createRequest(
                    requester = operator,
                    target = player,
                    silent = flags.silent,
                    direction = TeleportRequest.Direction.HERE,
                )
            } else {
                requestSend(operator, player, target, silent = flags.silent)
            }
            return
        }
        val moved = move(
            player = player,
            destination = target.location.clone(),
            recipient = target,
            silent = flags.silent,
            failureRecipients = listOf(player, operator),
        )
        if (moved) {
            operator.sendMessage(l10n.teleportation.teleportOperationSucceeded(player.name, target.name))
        }
    }

    /**
     * Asks only [player] for consent. [target] does not have to accept.
     */
    private fun requestSend(
        operator: CommandSender,
        player: Player,
        target: Player,
        silent: Boolean,
    ) {
        val operatorId = (operator as? Player)?.uniqueId
        val result = requestService.createSend(
            requesterId = operatorId ?: TeleportRequest.CONSOLE_ID,
            requesterName = operator.name,
            target = TeleportRequestService.Recipient(player.uniqueId, player.name),
            destination = TeleportRequestService.Recipient(target.uniqueId, target.name),
            silent = silent,
        )
        when (result) {
            is TeleportRequestService.CreateResult.Created -> {
                if (operatorId != player.uniqueId) {
                    operator.sendMessage(
                        l10n.teleportation.teleportRequestCreated(player.name, ttl = result.request.ttl()),
                    )
                }
                player.sendMessage(
                    l10n.teleportation.teleportSendRequestReceived(operator.name, destination = target.name),
                )
                scheduleExpiration(result.request)
            }
            TeleportRequestService.CreateResult.AlreadyPending -> {
                operator.sendMessage(l10n.teleportation.errorTeleportRequestPending)
            }
            TeleportRequestService.CreateResult.SelfTarget -> {
                operator.sendMessage(l10n.teleportation.errorTeleportSelf)
            }
        }
    }

    suspend fun all(
        operator: CommandSender,
        requestedTarget: Player?,
        flags: TeleportFlags = TeleportFlags(),
    ) {
        val result = validator.all(operator, requestedTarget, flags)
        val target = when (result) {
            is ValidationResult.Valid -> {
                result.value
            }
            is ValidationResult.Invalid -> {
                reportValidationErrors(operator, result.errors)
                return
            }
        }
        if (!flags.force) {
            val players = server.onlinePlayers.filter {
                it.uniqueId != target.uniqueId
            }
            val playersById = players.associateBy { it.uniqueId }
            val recipients = players.map {
                TeleportRequestService.Recipient(it.uniqueId, it.name)
            }
            val result = requestService.createHereForMany(
                requesterId = target.uniqueId,
                requesterName = target.name,
                recipients = recipients,
                silent = flags.silent,
            )
            when (result) {
                is TeleportRequestService.CreateManyResult.Created -> {
                    result.requests.forEach { request ->
                        notifyRequestTarget(
                            target = playersById[request.targetId],
                            request = request,
                            direction = TeleportRequest.Direction.HERE,
                        )
                    }
                    notifyOperatorAndRequester(
                        operator,
                        target,
                        l10n.teleportation.teleportRequestsCreated(result.requests.size),
                    )
                }
                TeleportRequestService.CreateManyResult.NoRecipients -> {
                    notifyOperatorAndRequester(
                        operator,
                        target,
                        l10n.teleportation.teleportRequestsCreated(0),
                    )
                }
                TeleportRequestService.CreateManyResult.SelfTarget -> {
                    notifyOperatorAndRequester(
                        operator,
                        target,
                        l10n.teleportation.errorTeleportSelf,
                    )
                }
                TeleportRequestService.CreateManyResult.AlreadyPending -> {
                    notifyOperatorAndRequester(
                        operator,
                        target,
                        l10n.teleportation.errorTeleportRequestPending,
                    )
                }
            }
            return
        }

        val destination = target.location.clone()
        val players = server.onlinePlayers.filter {
            it.uniqueId != target.uniqueId
        }

        var succeeded = 0
        var failed = 0
        players.forEach { player ->
            try {
                val moved = move(
                    player = player,
                    destination = destination.clone(),
                    // Prevent spamming the recipient
                    recipient = null,
                    silent = flags.silent,
                    options = PlayerTeleporter.TeleportOptions(
                        playSound = players.size < 5,
                    ),
                )
                if (moved) succeeded++ else failed++
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                failed++

                logSync.error(exception) {
                    "Bulk teleport failed for player ${player.uniqueId} to ${target.uniqueId}"
                }
            }
        }
        operator.sendMessage(l10n.teleportation.teleportBulkSummary(succeeded, failed))
    }

    suspend fun position(
        player: Player,
        x: Double,
        y: Double,
        z: Double,
        yaw: Float? = null,
        pitch: Float? = null,
    ) {
        if (!validate(player, validator.position(player, x, y, z, yaw, pitch))) {
            return
        }
        val currentLocation = player.location
        val destination = Location(
            player.world,
            x,
            y,
            z,
            yaw ?: currentLocation.yaw,
            pitch ?: currentLocation.pitch,
        )
        if (move(player, destination, recipient = null, silent = true)) {
            // A world border can change the destination
            val location = player.location
            val isAtDestination = hypot(location.x - x, location.z - z) < 1.0
            player.sendMessage(
                if (isAtDestination) {
                    l10n.teleportation.teleportedToCoordinate(x, y, z)
                } else {
                    l10n.teleportation.teleportedToCoordinate(location.blockX, location.blockY, location.blockZ)
                },
            )
        }
    }

    suspend fun top(player: Player) {
        if (!validate(player, validator.top(player))) {
            return
        }
        val options = PlayerTeleporter.TeleportOptions(
            adjustYForSafety = true,
            snapToBlockCenter = true,
        )
        if (move(player, player.location, recipient = null, silent = true, options = options)) {
            reportLocation(player)
        }
    }

    suspend fun jump(player: Player) {
        if (!validate(player, validator.jump(player))) {
            return
        }
        // Includes fluids, so that the player does not land under lava or water
        val block = player.getTargetBlockExact(MAX_JUMP_DISTANCE, FluidCollisionMode.ALWAYS)
        if (block == null) {
            player.sendMessage(l10n.teleportation.errorNoBlockInSight)
            return
        }
        if (block.isTeleportHazard()) {
            player.sendMessage(l10n.teleportation.errorCouldNotFindSafeLocation)
            return
        }
        val current = player.location
        val destination = Location(
            block.world,
            block.x + 0.5,
            block.y + 1.0,
            block.z + 0.5,
            current.yaw,
            current.pitch,
        )
        val options = PlayerTeleporter.TeleportOptions(raiseAboveTerrain = true)
        if (move(player, destination, recipient = null, silent = true, options = options)) {
            reportLocation(player)
        }
    }

    private fun reportLocation(player: Player) {
        // The destination can be adjusted, thus read where the player is now
        val location = player.location
        player.sendMessage(
            l10n.teleportation.teleportedToCoordinate(location.blockX, location.blockY, location.blockZ),
        )
    }

    suspend fun random(player: Player) {
        if (!validate(player, validator.random(player))) {
            return
        }
        cooldown.throttle(5.seconds, player, "rtp")
        player.sendMessage(l10n.teleportation.searchingForSafeLocation)

        val options = PlayerTeleporter.TeleportOptions(
            adjustYForSafety = true,
            snapToBlockCenter = true,
        )
        for (destination in findRandomLocation.candidates(player, attempts = 5)) {
            val moved = move(
                player = player,
                destination = destination,
                recipient = null,
                silent = true,
                options = options,
                // The next candidate can be successful
                failureRecipients = emptyList(),
            )
            if (moved) {
                val location = player.location
                player.sendMessage(
                    l10n.teleportation.teleportedToCoordinate(location.x.toInt(), location.y.toInt(), location.z.toInt()),
                )
                return
            }
        }
        player.sendMessage(l10n.teleportation.errorCouldNotFindSafeLocation)
    }

    suspend fun back(
        operator: CommandSender,
        target: Player,
    ) {
        if (!validate(operator, validator.back(operator, target))) {
            return
        }
        when (val history = historyStorage.retrieve(target.uniqueId)) {
            TeleportHistoryStorage.Lookup.Missing -> {
                operator.sendMessage(l10n.teleportation.errorTeleportHistoryMissing)
            }
            TeleportHistoryStorage.Lookup.Unavailable -> {
                operator.sendMessage(l10n.teleportation.errorTeleportHistoryWorldUnavailable)
            }
            is TeleportHistoryStorage.Lookup.Found -> {
                val moved = move(
                    player = target,
                    destination = history.location,
                    recipient = null,
                    silent = true,
                    failureRecipients = listOf(target, operator),
                )
                if (moved) {
                    // A world border can change the destination
                    val location = target.location
                    operator.sendMessage(
                        l10n.teleportation.teleportBackCompleted(
                            name = target.name,
                            world = location.world.name,
                            x = location.blockX,
                            y = location.blockY,
                            z = location.blockZ,
                        ),
                    )
                }
            }
        }
    }

    private fun validate(
        sender: CommandSender,
        result: ValidationResult<Unit>,
    ): Boolean = when (result) {
        is ValidationResult.Valid -> {
            true
        }
        is ValidationResult.Invalid -> {
            reportValidationErrors(sender, result.errors)
            false
        }
    }

    private fun reportValidationErrors(
        sender: CommandSender,
        errors: List<ValidationError>,
    ) {
        errors.forEach { error ->
            when (error) {
                is TeleportValidationError.MissingPermission -> {
                    sender.sendMessage(l10n.teleportation.errorTeleportPermission)
                }
                TeleportValidationError.TargetOffline -> {
                    sender.sendMessage(l10n.teleportation.errorTeleportTargetOffline)
                }
                TeleportValidationError.SelfTarget -> {
                    sender.sendMessage(l10n.teleportation.errorTeleportSelf)
                }
                TeleportValidationError.ExplicitTargetRequired -> {
                    sender.sendMessage(l10n.teleportation.errorTeleportExplicitTargetRequired)
                }
                TeleportValidationError.InvalidCoordinates -> {
                    sender.sendMessage(l10n.teleportation.errorTeleportCoordinatesInvalid)
                }
            }
        }
    }

    private fun requesterOf(request: TeleportRequest): CommandSender? = if (request.requesterId == TeleportRequest.CONSOLE_ID) {
        server.consoleSender
    } else {
        server.getPlayer(request.requesterId)
    }

    private suspend fun move(
        player: Player,
        destination: Location,
        recipient: Player?,
        silent: Boolean,
        options: PlayerTeleporter.TeleportOptions = PlayerTeleporter.TeleportOptions(),
        failureRecipients: List<CommandSender> = listOf(player),
    ): Boolean {
        try {
            playerTeleporter.move(
                player = player,
                destination = destination,
                cause = TeleportCause.COMMAND,
                options = options.copy(playSound = options.playSound && !silent),
            )
        } catch (_: SafeDestinationNotFoundException) {
            failureRecipients.distinct().forEach {
                it.sendMessage(l10n.teleportation.errorCouldNotFindSafeLocation)
            }
            return false
        } catch (_: TeleportFailedException) {
            failureRecipients.distinct().forEach {
                it.sendMessage(l10n.teleportation.errorTeleportFailed)
            }
            return false
        }

        if (!silent && recipient != null && recipient.uniqueId != player.uniqueId && recipient.isOnline) {
            recipient.sendMessage(l10n.teleportation.teleportReceived(player.name))
        }
        return true
    }

    private fun createRequest(
        requester: Player,
        target: Player,
        silent: Boolean,
        direction: TeleportRequest.Direction = TeleportRequest.Direction.TO,
    ) {
        val result = when (direction) {
            TeleportRequest.Direction.TO -> {
                requestService.create(
                    requesterId = requester.uniqueId,
                    requesterName = requester.name,
                    targetId = target.uniqueId,
                    targetName = target.name,
                    silent = silent,
                )
            }
            TeleportRequest.Direction.HERE -> {
                requestService.createHere(
                    requesterId = requester.uniqueId,
                    requesterName = requester.name,
                    targetId = target.uniqueId,
                    targetName = target.name,
                    silent = silent,
                )
            }
            TeleportRequest.Direction.SEND -> {
                error("requestSend makes these requests")
            }
        }

        when (result) {
            is TeleportRequestService.CreateResult.Created -> {
                requester.sendMessage(l10n.teleportation.teleportRequestCreated(target.name, ttl = result.request.ttl()))
                notifyRequestTarget(target, result.request, direction)
            }
            TeleportRequestService.CreateResult.AlreadyPending -> {
                requester.sendMessage(l10n.teleportation.errorTeleportRequestPending)
            }
            TeleportRequestService.CreateResult.SelfTarget -> {
                requester.sendMessage(l10n.teleportation.errorTeleportSelf)
            }
        }
    }

    private fun notifyRequestTarget(
        target: Player?,
        request: TeleportRequest,
        direction: TeleportRequest.Direction,
    ) {
        target?.sendMessage(
            if (direction == TeleportRequest.Direction.TO) {
                l10n.teleportation.teleportRequestReceived(request.requesterName)
            } else {
                l10n.teleportation.teleportHereRequestReceived(request.requesterName)
            },
        )
        scheduleExpiration(request)
    }

    /**
     * Schedules the message that tells both players that [request] expired.
     */
    internal fun scheduleExpiration(request: TeleportRequest) {
        timer.scheduleOnce(
            identifier = "teleport-request-${request.requesterId}-${request.targetId}",
            delay = request.timeUntilExpiry(),
            work = {
                val expired = requestService.expire(request.requesterId, request.targetId, request.createdAt)
                if (expired != null) {
                    withContext(plugin.minecraftDispatcher) {
                        requesterOf(expired)?.sendMessage(
                            l10n.teleportation.teleportRequestSentExpired(expired.targetName),
                        )
                        server.getPlayer(expired.targetId)?.sendMessage(
                            l10n.teleportation.teleportRequestExpired(expired.requesterName),
                        )
                    }
                }
            },
        )
    }

    private fun notifyOperatorAndRequester(
        operator: CommandSender,
        requester: Player,
        message: Component,
    ) {
        operator.sendMessage(message)
        if ((operator as? Player)?.uniqueId != requester.uniqueId) {
            requester.sendMessage(message)
        }
    }
}

private fun TeleportRequest.ttl() = Duration
    .between(Instant.now(), expiresAt)
    .let { remaining ->
        Duration.ofSeconds(remaining.seconds + if (remaining.nano == 0) 0 else 1)
    }.toKotlinDuration()

private fun TeleportRequest.timeUntilExpiry(): kotlin.time.Duration {
    val remaining = Duration.between(Instant.now(), expiresAt).toKotlinDuration()
    if (remaining.isNegative()) return kotlin.time.Duration.ZERO

    val milliseconds = remaining.inWholeMilliseconds
    val hasSubMillisecondRemainder = remaining.inWholeNanoseconds % 1_000_000L != 0L
    return (milliseconds + if (hasSubMillisecondRemainder) 1 else 0).milliseconds
}
