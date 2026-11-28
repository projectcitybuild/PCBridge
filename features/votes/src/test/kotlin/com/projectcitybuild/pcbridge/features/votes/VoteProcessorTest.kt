package com.projectcitybuild.pcbridge.features.votes

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.MinecraftVoteRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.VoteHttpService
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.VoteRecordResult
import com.projectcitybuild.pcbridge.runtime.playerlookup.PlayerLookup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import net.kyori.adventure.text.Component
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.bukkit.Server
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import retrofit2.HttpException
import retrofit2.Response
import java.net.SocketTimeoutException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermission
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.logging.Logger
import kotlin.coroutines.EmptyCoroutineContext

class VoteProcessorTest {
    @TempDir
    lateinit var temporaryDirectory: Path

    @Test
    fun `API creation is announced once and duplicate events keep the same event ID`() = runTest {
        val playerLookup = org.mockito.kotlin.mock<PlayerLookup>()
        val voteHttpService = org.mockito.kotlin.mock<VoteHttpService>()
        val server = org.mockito.kotlin.mock<Server>()
        val playerUuid = UUID.fromString("652a2bc4-e8cd-405d-b7b6-98156ee2dc09")
        whenever(playerLookup.findUuid("ExamplePlayer")).thenReturn(playerUuid)
        whenever(voteHttpService.record(any())).thenReturn(
            VoteRecordResult.CREATED,
            VoteRecordResult.ALREADY_RECORDED,
        )
        val store = PendingVoteStore(temporaryDirectory.resolve("queue.json"))
        val processor = processor(
            playerLookup,
            voteHttpService,
            server,
            store,
        )
        val vote = testVote()

        processor.process(vote)
        processor(playerLookup, voteHttpService, server, store).process(vote)

        verify(server).broadcast(l10n.votes.announcement("ExamplePlayer", "ExampleVoteSite"))
        val request = argumentCaptor<MinecraftVoteRequest>()
        verify(voteHttpService, org.mockito.kotlin.times(2)).record(request.capture())
        assertEquals(request.firstValue.eventId, request.secondValue.eventId)
        assertEquals(playerUuid.toString(), request.firstValue.playerUuid)
        assertEquals("ExamplePlayer", request.firstValue.username)
        assertEquals("ExampleVoteSite", request.firstValue.serviceName)
        assertEquals("203.0.113.10", request.firstValue.address)
        assertEquals(1735689600123, request.firstValue.timestamp)
    }

    @Test
    fun `network failure persists the same vote and retry resumes after restart`() = runTest {
        val file = temporaryDirectory.resolve("pending/queue.json")
        var now = 1_000L
        val firstStore = PendingVoteStore(file) { now }
        val playerLookup = org.mockito.kotlin.mock<PlayerLookup>()
        val voteHttpService = org.mockito.kotlin.mock<VoteHttpService>()
        val server = org.mockito.kotlin.mock<Server>()
        whenever(playerLookup.findUuid("ExamplePlayer")).thenReturn(UUID.randomUUID())
        doThrow(RuntimeException(SocketTimeoutException("timed out"))).whenever(voteHttpService).record(any())

        assertVoteNotAccepted {
            processor(playerLookup, voteHttpService, server, firstStore).process(testVote())
        }

        val pendingBeforeRestart = firstStore.due(Long.MAX_VALUE).single()
        assertEquals(1, pendingBeforeRestart.attempts)
        assertEquals("network failure", pendingBeforeRestart.failure)

        now += 5_001
        val restartedStore = PendingVoteStore(file) { now }
        whenever(voteHttpService.record(any())).thenReturn(VoteRecordResult.CREATED)
        processor(playerLookup, voteHttpService, server, restartedStore).process(testVote())

        val request = argumentCaptor<MinecraftVoteRequest>()
        verify(voteHttpService, org.mockito.kotlin.times(2)).record(request.capture())
        assertEquals(pendingBeforeRestart.eventId, request.secondValue.eventId)
        assertEquals(0, restartedStore.pendingCount())
        verify(server).broadcast(l10n.votes.announcement("ExamplePlayer", "ExampleVoteSite"))
    }

    @Test
    fun `server error is retained for retry`() = runTest {
        val playerLookup = org.mockito.kotlin.mock<PlayerLookup>()
        val voteHttpService = org.mockito.kotlin.mock<VoteHttpService>()
        val server = org.mockito.kotlin.mock<Server>()
        whenever(playerLookup.findUuid("ExamplePlayer")).thenReturn(UUID.randomUUID())
        doThrow(HttpException(Response.error<ResponseBody>(503, "".toResponseBody())))
            .whenever(voteHttpService)
            .record(any())
        val store = PendingVoteStore(temporaryDirectory.resolve("server-error.json"))

        assertVoteNotAccepted {
            processor(playerLookup, voteHttpService, server, store).process(testVote())
        }

        val pending = store.get(store.eventIdFor(testVote()))
        assertEquals(PendingVoteStatus.PENDING, pending?.status)
        assertEquals("HTTP 503", pending?.failure)
        assertEquals(1, pending?.attempts)
        verify(server, never()).broadcast(any<Component>())
    }

    @Test
    fun `client error is permanently retained and is never acknowledged as success`() = runTest {
        val playerLookup = org.mockito.kotlin.mock<PlayerLookup>()
        val voteHttpService = org.mockito.kotlin.mock<VoteHttpService>()
        val server = org.mockito.kotlin.mock<Server>()
        whenever(playerLookup.findUuid("ExamplePlayer")).thenReturn(UUID.randomUUID())
        doThrow(HttpException(Response.error<ResponseBody>(422, "".toResponseBody())))
            .whenever(voteHttpService)
            .record(any())
        val store = PendingVoteStore(temporaryDirectory.resolve("rejected.json"))

        assertVoteNotAccepted {
            processor(playerLookup, voteHttpService, server, store).process(testVote())
        }

        val failed = store.get(store.eventIdFor(testVote()))
        assertEquals(PendingVoteStatus.FAILED, failed?.status)
        assertEquals("HTTP 422", failed?.failure)
        verify(server, never()).broadcast(any<Component>())
    }

    @Test
    fun `unknown player is permanently retained without an API request`() = runTest {
        val playerLookup = org.mockito.kotlin.mock<PlayerLookup>()
        val voteHttpService = org.mockito.kotlin.mock<VoteHttpService>()
        val server = org.mockito.kotlin.mock<Server>()
        whenever(playerLookup.findUuid("ExamplePlayer")).thenReturn(null)
        val store = PendingVoteStore(temporaryDirectory.resolve("unknown-player.json"))

        assertVoteNotAccepted {
            processor(playerLookup, voteHttpService, server, store).process(testVote())
        }

        assertEquals(0, store.pendingCount())
        assertEquals(1, store.failedCount())
        verify(voteHttpService, never()).record(any())
        verify(server, never()).broadcast(any<Component>())
    }

    @Test
    fun `announcement failure does not change successful API recording`() = runTest {
        val playerLookup = org.mockito.kotlin.mock<PlayerLookup>()
        val voteHttpService = org.mockito.kotlin.mock<VoteHttpService>()
        val server = org.mockito.kotlin.mock<Server>()
        whenever(playerLookup.findUuid("ExamplePlayer")).thenReturn(UUID.randomUUID())
        whenever(voteHttpService.record(any())).thenReturn(VoteRecordResult.CREATED)
        doThrow(IllegalStateException("broadcast unavailable")).whenever(server).broadcast(any<Component>())
        val store = PendingVoteStore(temporaryDirectory.resolve("broadcast-failure.json"))

        processor(playerLookup, voteHttpService, server, store).process(testVote())

        verify(voteHttpService).record(any())
        assertEquals(0, store.pendingCount())
        assertEquals(0, store.failedCount())
    }

    @Test
    fun `simultaneous duplicate votes are submitted and announced once`() = runTest {
        val playerLookup = org.mockito.kotlin.mock<PlayerLookup>()
        val voteHttpService = org.mockito.kotlin.mock<VoteHttpService>()
        val server = org.mockito.kotlin.mock<Server>()
        whenever(playerLookup.findUuid("ExamplePlayer")).thenReturn(UUID.randomUUID())
        whenever(voteHttpService.record(any())).thenReturn(VoteRecordResult.CREATED)
        val processor = processor(
            playerLookup,
            voteHttpService,
            server,
            PendingVoteStore(temporaryDirectory.resolve("concurrent.json")),
        )

        val first = async { processor.process(testVote()) }
        val second = async { processor.process(testVote()) }
        first.await()
        second.await()

        verify(voteHttpService).record(any())
        verify(server).broadcast(l10n.votes.announcement("ExamplePlayer", "ExampleVoteSite"))
    }

    @Test
    fun `queue writes a persistent file with restricted permissions`() = runTest {
        val file = temporaryDirectory.resolve("restricted/queue.json")
        val store = PendingVoteStore(file)

        store.enqueue(testVote())

        assertTrue(java.nio.file.Files.exists(file))
        assumeTrue(Files.getFileStore(temporaryDirectory).supportsFileAttributeView("posix"))
        assertEquals(
            setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE),
            Files.getPosixFilePermissions(file),
        )
        val reloaded = PendingVoteStore(file)
        assertNotNull(reloaded.due(Long.MAX_VALUE).singleOrNull())
        assertNull(reloaded.get("missing-event"))
    }

    @Test
    fun `event IDs are stable for an installation and distinct across installations`() {
        val vote = testVote()
        val firstStore = PendingVoteStore(temporaryDirectory.resolve("installation-one/queue.json"))
        val restartedStore = PendingVoteStore(temporaryDirectory.resolve("installation-one/queue.json"))
        val secondStore = PendingVoteStore(temporaryDirectory.resolve("installation-two/queue.json"))

        assertEquals(firstStore.eventIdFor(vote), restartedStore.eventIdFor(vote))
        assertNotEquals(firstStore.eventIdFor(vote), secondStore.eventIdFor(vote))
    }

    @Test
    fun `retry worker resumes durable votes when started`() = runTest {
        val file = temporaryDirectory.resolve("worker/queue.json")
        PendingVoteStore(file).enqueue(testVote())
        val store = PendingVoteStore(file)
        val playerLookup = org.mockito.kotlin.mock<PlayerLookup>()
        val voteHttpService = org.mockito.kotlin.mock<VoteHttpService>()
        val server = org.mockito.kotlin.mock<Server>()
        val announced = CountDownLatch(1)
        whenever(playerLookup.findUuid("ExamplePlayer")).thenReturn(UUID.randomUUID())
        whenever(voteHttpService.record(any())).thenReturn(VoteRecordResult.CREATED)
        org.mockito.kotlin.doAnswer {
            announced.countDown()
            1
        }.whenever(server).broadcast(any<Component>())
        val processor = processor(playerLookup, voteHttpService, server, store)

        processor.start()
        try {
            assertTrue(withContext(Dispatchers.IO) { announced.await(5, TimeUnit.SECONDS) })
            assertEquals(0, store.pendingCount())
        } finally {
            processor.stop()
        }
    }

    private fun processor(
        playerLookup: PlayerLookup,
        voteHttpService: VoteHttpService,
        server: Server,
        store: PendingVoteStore,
    ) = VoteProcessor(
        playerLookup = playerLookup,
        voteHttpService = voteHttpService,
        server = server,
        minecraftDispatcher = { EmptyCoroutineContext },
        logger = Logger.getLogger("VoteProcessorTest").apply { useParentHandlers = false },
        pendingVotes = store,
    )

    private suspend fun assertVoteNotAccepted(action: suspend () -> Unit) {
        try {
            action()
            error("Expected the vote to be rejected")
        } catch (_: VoteNotAcceptedException) {
            // Expected: the vote is retained, but is not acknowledged as accepted.
        }
    }

    private fun testVote() = Vote("ExampleVoteSite", "ExamplePlayer", "203.0.113.10", 1735689600123)
}
