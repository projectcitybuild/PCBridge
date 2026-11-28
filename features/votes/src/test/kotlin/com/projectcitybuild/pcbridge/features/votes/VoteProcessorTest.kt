package com.projectcitybuild.pcbridge.features.votes

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.MinecraftVoteRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.VoteHttpService
import com.projectcitybuild.pcbridge.runtime.playerlookup.PlayerLookup
import kotlinx.coroutines.test.runTest
import net.kyori.adventure.text.Component
import org.bukkit.Server
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.util.UUID
import java.util.logging.Logger
import kotlin.coroutines.EmptyCoroutineContext

class VoteProcessorTest {
    @Test
    fun `resolves player announces and submits matching API fields`() = runTest {
        val playerLookup = org.mockito.kotlin.mock<PlayerLookup>()
        val voteHttpService = org.mockito.kotlin.mock<VoteHttpService>()
        val server = org.mockito.kotlin.mock<Server>()
        val playerUuid = UUID.fromString("652a2bc4-e8cd-405d-b7b6-98156ee2dc09")
        whenever(playerLookup.findUuid("ExamplePlayer")).thenReturn(playerUuid)
        val processor = processor(playerLookup, voteHttpService, server)
        val vote = Vote("ExampleVoteSite", "ExamplePlayer", "203.0.113.10", 1735689600123)

        processor.process(vote)

        verify(server).broadcast(l10n.votes.announcement("ExamplePlayer", "ExampleVoteSite"))
        val request = argumentCaptor<MinecraftVoteRequest>()
        verify(voteHttpService).record(request.capture())
        assertEquals(UUID.fromString(request.firstValue.eventId).toString(), request.firstValue.eventId)
        assertEquals(playerUuid.toString(), request.firstValue.playerUuid)
        assertEquals("ExamplePlayer", request.firstValue.username)
        assertEquals("ExampleVoteSite", request.firstValue.serviceName)
        assertEquals("203.0.113.10", request.firstValue.address)
        assertEquals(1735689600123, request.firstValue.timestamp)
    }

    @Test
    fun `unknown player is not announced or submitted`() = runTest {
        val playerLookup = org.mockito.kotlin.mock<PlayerLookup>()
        val voteHttpService = org.mockito.kotlin.mock<VoteHttpService>()
        val server = org.mockito.kotlin.mock<Server>()
        whenever(playerLookup.findUuid("ExamplePlayer")).thenReturn(null)

        processor(playerLookup, voteHttpService, server)
            .process(Vote("ExampleVoteSite", "ExamplePlayer", "203.0.113.10", 1735689600123))

        verify(server, never()).broadcast(any<Component>())
        verify(voteHttpService, never()).record(any<MinecraftVoteRequest>())
    }

    @Test
    fun `API failure does not prevent the vote announcement`() = runTest {
        val playerLookup = org.mockito.kotlin.mock<PlayerLookup>()
        val voteHttpService = org.mockito.kotlin.mock<VoteHttpService>()
        val server = org.mockito.kotlin.mock<Server>()
        whenever(playerLookup.findUuid("ExamplePlayer")).thenReturn(UUID.randomUUID())
        doThrow(IllegalStateException("API unavailable")).whenever(voteHttpService).record(any())

        processor(playerLookup, voteHttpService, server)
            .process(Vote("ExampleVoteSite", "ExamplePlayer", "203.0.113.10", 1735689600123))

        verify(server).broadcast(l10n.votes.announcement("ExamplePlayer", "ExampleVoteSite"))
    }

    private fun processor(
        playerLookup: PlayerLookup,
        voteHttpService: VoteHttpService,
        server: Server,
    ) = VoteProcessor(
        playerLookup = playerLookup,
        voteHttpService = voteHttpService,
        server = server,
        minecraftDispatcher = { EmptyCoroutineContext },
        logger = Logger.getLogger("VoteProcessorTest").apply { useParentHandlers = false },
    )
}
