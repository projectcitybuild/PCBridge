package com.projectcitybuild.pcbridge.features.votes

import com.projectcitybuild.pcbridge.features.votes.domain.services.VoteServer
import com.projectcitybuild.pcbridge.runtime.lifecycle.BackgroundService
import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownReason
import com.projectcitybuild.pcbridge.runtime.lifecycle.StartReason
import com.projectcitybuild.pcbridge.runtime.lifecycle.StartStage

class VoteBackgroundService(
    private val voteServer: VoteServer,
) : BackgroundService {
    override val priority = 100

    // Votes come from outside, thus accept them only when the rest is ready.
    // They also stop first, before the outbox that keeps them.
    override val stage = StartStage.AFTER_HTTP_SERVER

    override suspend fun start(reason: StartReason) = voteServer.start()

    override suspend fun stop(reason: ShutdownReason) = voteServer.stop(keepSocket = reason == ShutdownReason.ENGINE_SWAP)
}
