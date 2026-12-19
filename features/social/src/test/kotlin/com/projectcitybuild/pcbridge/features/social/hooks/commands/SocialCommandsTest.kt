package com.projectcitybuild.pcbridge.features.social.hooks.commands

import com.mojang.brigadier.CommandDispatcher
import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParserError
import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.FriendRequestOutcome
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.FriendRequests
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.SocialAccount
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.SocialHttpService
import com.projectcitybuild.pcbridge.features.social.domain.SocialService
import com.projectcitybuild.pcbridge.platform.paper.commands.BrigadierCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.CoroutineScopeCommandTaskExecutor
import com.projectcitybuild.pcbridge.runtime.playerlookup.PlayerLookup
import com.projectcitybuild.pcbridge.runtime.social.PlayerBlocks
import io.papermc.paper.command.brigadier.CommandSourceStack
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.bukkit.Server
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyBlocking
import org.mockito.kotlin.whenever
import java.util.UUID

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class SocialCommandsTest {
    private val senderUuid = UUID.randomUUID()
    private val alexUuid = UUID.randomUUID()
    private val steveUuid = UUID.randomUUID()

    private val sender = mock<Player> {
        on { uniqueId } doReturn senderUuid
        on { name } doReturn "Notch"
        on { hasPermission(any<String>()) } doReturn true
    }
    private val alex = mock<Player> {
        on { uniqueId } doReturn alexUuid
        on { name } doReturn "Alex"
        on { isOnline } doReturn true
    }
    private val server = mock<Server>()
    private val plugin = mock<Plugin>()
    private val http = mock<SocialHttpService>()
    private val playerLookup = mock<PlayerLookup> {
        onBlocking { findUuid("Alex") } doReturn alexUuid
        onBlocking { findUuid("Steve") } doReturn steveUuid
    }
    private val playerBlocks = mock<PlayerBlocks>()
    private val socialService = SocialService(server, http, playerLookup, playerBlocks)

    private val alexAccount = SocialAccount(name = "Alex", uuids = listOf(alexUuid))
    private val steveAccount = SocialAccount(name = "Steve", uuids = listOf(steveUuid))

    init {
        whenever(plugin.server).thenReturn(server)
        whenever(server.onlinePlayers).thenReturn(listOf(sender, alex))
        whenever(server.getPlayer(alexUuid)).thenReturn(alex)
    }

    private suspend fun TestScope.run(input: String) {
        val executor = CoroutineScopeCommandTaskExecutor(this)
        val command: BrigadierCommand = when (input.substringBefore(" ")) {
            "block" -> BlockCommand(plugin, socialService, executor)
            else -> FriendCommand(plugin, socialService, executor)
        }
        val dispatcher = CommandDispatcher<CommandSourceStack>().also { it.root.addChild(command.literal()) }
        val source = mock<CommandSourceStack> { on { sender } doReturn this@SocialCommandsTest.sender }
        dispatcher.execute(input, source)
        runCurrent()
        advanceUntilIdle()
    }

    @Test
    fun `block add blocks the player`() = runTest {
        http.stub { onBlocking { block(senderUuid, alexUuid) } doReturn alexAccount }

        run("block add Alex")

        verifyBlocking(playerBlocks) { applyBlockLocally(senderUuid, listOf(alexUuid, alexUuid)) }
        verify(sender).sendMessage(l10n.social.playerBlocked("Alex"))
    }

    @Test
    fun `block add shows the API's reason when the block is refused`() = runTest {
        http.stub {
            onBlocking { block(senderUuid, alexUuid) } doAnswer { throw ResponseParserError.Forbidden("Staff members can't be blocked.") }
        }

        run("block add Alex")

        verify(sender).sendMessage(l10n.errors.commandErrorWithPrefix("Staff members can't be blocked."))
        verify(sender, never()).sendMessage(l10n.social.playerBlocked("Alex"))
    }

    @Test
    fun `block add reports a player that can't be found`() = runTest {
        run("block add Ghost")

        verify(sender).sendMessage(l10n.errors.commandErrorWithPrefix(l10n.errors.errorPlayerNotFound("Ghost")))
        verifyBlocking(http, never()) { block(any(), any()) }
    }

    @Test
    fun `block remove unblocks the player`() = runTest {
        run("block remove Alex")

        verifyBlocking(http) { unblock(senderUuid, alexUuid) }
        verify(sender).sendMessage(l10n.social.playerUnblocked("Alex"))
    }

    @Test
    fun `block list shows blocked players`() = runTest {
        http.stub { onBlocking { blocks(senderUuid) } doReturn listOf(alexAccount, steveAccount) }

        run("block list")

        verify(sender).sendMessage(l10n.social.blockList(listOf("Alex", "Steve")))
    }

    @Test
    fun `block with no arguments shows an empty block list`() = runTest {
        http.stub { onBlocking { blocks(senderUuid) } doReturn emptyList() }

        run("block")

        verify(sender).sendMessage(l10n.social.blockListEmpty)
    }

    @Test
    fun `friend add sends a request and notifies the online target`() = runTest {
        http.stub { onBlocking { sendFriendRequest(senderUuid, alexUuid) } doReturn FriendRequestOutcome.SENT }

        run("friend add Alex")

        verify(sender).sendMessage(l10n.social.friendRequestSent("Alex"))
        verify(alex).sendMessage(l10n.social.friendRequestReceived("Notch"))
    }

    @Test
    fun `friend add accepts the target's pending request`() = runTest {
        http.stub { onBlocking { sendFriendRequest(senderUuid, alexUuid) } doReturn FriendRequestOutcome.ACCEPTED }

        run("friend add Alex")

        verify(sender).sendMessage(l10n.social.friendAdded("Alex"))
        verify(alex).sendMessage(l10n.social.friendAdded("Notch"))
    }

    @Test
    fun `friend accept adds the friend and notifies them`() = runTest {
        run("friend accept Alex")

        verifyBlocking(http) { acceptFriendRequest(senderUuid, alexUuid) }
        verify(sender).sendMessage(l10n.social.friendAdded("Alex"))
        verify(alex).sendMessage(l10n.social.friendAdded("Notch"))
    }

    @Test
    fun `friend decline declines the request`() = runTest {
        run("friend decline Alex")

        verifyBlocking(http) { declineFriendRequest(senderUuid, alexUuid) }
        verify(sender).sendMessage(l10n.social.friendRequestDeclined("Alex"))
    }

    @Test
    fun `friend remove removes the friend`() = runTest {
        run("friend remove Alex")

        verifyBlocking(http) { removeFriend(senderUuid, alexUuid) }
        verify(sender).sendMessage(l10n.social.friendRemoved("Alex"))
    }

    @Test
    fun `friend list shows online friends first`() = runTest {
        http.stub { onBlocking { friends(senderUuid) } doReturn listOf(steveAccount, alexAccount) }

        run("friend list")

        verify(sender).sendMessage(l10n.social.friendList(listOf("Alex" to true, "Steve" to false)))
    }

    @Test
    fun `friend with no arguments shows an empty friend list`() = runTest {
        http.stub { onBlocking { friends(senderUuid) } doReturn emptyList() }

        run("friend")

        verify(sender).sendMessage(l10n.social.friendListEmpty)
    }

    @Test
    fun `friend requests shows incoming and outgoing requests`() = runTest {
        val requests = FriendRequests(incoming = listOf(alexAccount), outgoing = listOf(steveAccount))
        http.stub { onBlocking { friendRequests(senderUuid) } doReturn requests }

        run("friend requests")

        verify(sender).sendMessage(l10n.social.incomingFriendRequest("Alex"))
        verify(sender).sendMessage(l10n.social.outgoingFriendRequests(listOf("Steve")))
    }

    @Test
    fun `friend requests says when there are none`() = runTest {
        http.stub {
            onBlocking { friendRequests(senderUuid) } doReturn FriendRequests(incoming = emptyList(), outgoing = emptyList())
        }

        run("friend requests")

        verify(sender).sendMessage(l10n.social.friendRequestsEmpty)
    }
}
