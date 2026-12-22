package com.projectcitybuild.pcbridge.features.bans.hooks.listeners

import com.projectcitybuild.pcbridge.core.outbox.contracts.PersistenceFailure
import com.projectcitybuild.pcbridge.features.bans.domain.actions.CreateUuidBan
import com.projectcitybuild.pcbridge.features.bans.domain.data.LocalBan
import com.projectcitybuild.pcbridge.features.bans.hooks.dialogs.CreateBanDialog
import io.papermc.paper.connection.PlayerGameConnection
import io.papermc.paper.dialog.DialogResponseView
import io.papermc.paper.event.player.PlayerCustomClickEvent
import kotlinx.coroutines.test.runTest
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import org.bukkit.Server
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerKickEvent
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.clearInvocations
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import java.time.Instant
import java.util.UUID

class BanDialogListenerTest {
    private val createUuidBan = mock<CreateUuidBan>()
    private val server = mock<Server>()
    private val listener = BanDialogListener(server, createUuidBan)
    private val moderatorId = UUID.randomUUID()
    private val moderator = mock<Player>()
    private val targetId = UUID.randomUUID()
    private val target = mock<Player>()

    @BeforeEach
    fun setUp() {
        whenever(moderator.uniqueId).thenReturn(moderatorId)
        whenever(moderator.name).thenReturn("Moderator")
        whenever(moderator.hasPermission("pcbridge.bans.manage")).thenReturn(true)
        whenever(target.uniqueId).thenReturn(targetId)
        whenever(server.onlinePlayers).thenReturn(setOf(moderator, target))
    }

    @Test
    fun `ignores unrelated dialog clicks`() = runTest {
        listener.onPlayerCustomClickEvent(submission(identifier = Key.key("pcbridge:other")))

        verifyNoInteractions(createUuidBan)
    }

    @Test
    fun `submission bans the trimmed player name and kicks only the banned player`() = runTest {
        val ban = LocalBan(
            eventId = UUID.randomUUID(),
            playerUuid = targetId,
            playerAlias = "Steve",
            bannerUuid = moderatorId,
            bannerAlias = "Moderator",
            reason = "Griefing",
            additionalInfo = "Context",
            createdAt = Instant.EPOCH,
        )
        whenever(createUuidBan.create("Steve", moderatorId, "Moderator", "Griefing", "Context"))
            .thenReturn(CreateUuidBan.Creation(ban, targetId, ban.eventId))

        listener.onPlayerCustomClickEvent(submission(player = " Steve ", reason = " Griefing ", info = " Context "))

        verify(target).kick(any(), eq(PlayerKickEvent.Cause.BANNED))
        verify(moderator, never()).kick(any(), any())
        verify(server).broadcast(any<Component>())
    }

    @Test
    fun `ban that cannot be created is reported to the moderator and has no effect on players`() = runTest {
        listOf(
            PersistenceFailure("disk full"),
            CreateUuidBan.PlayerNotFound(),
            CreateUuidBan.PlayerAlreadyBanned(),
        ).forEach { failure ->
            clearInvocations(moderator)
            whenever(createUuidBan.create(any(), anyOrNull(), anyOrNull(), any(), anyOrNull()))
                .thenAnswer { throw failure }

            listener.onPlayerCustomClickEvent(submission())

            verify(moderator).sendMessage(any<Component>())
        }
        verify(target, never()).kick(any(), any())
        verify(server, never()).broadcast(any<Component>())
    }

    @Test
    fun `player without permission cannot ban with a forged dialog click`() = runTest {
        whenever(moderator.hasPermission("pcbridge.bans.manage")).thenReturn(false)

        listener.onPlayerCustomClickEvent(submission())

        verifyNoInteractions(createUuidBan)
        verify(moderator).sendMessage(any<Component>())
    }

    @Test
    fun `click without an in-game player cannot ban`() = runTest {
        val event = submission()
        whenever(event.commonConnection).thenReturn(null)

        listener.onPlayerCustomClickEvent(event)

        verifyNoInteractions(createUuidBan)
    }

    private fun submission(
        identifier: Key = CreateBanDialog.submitBanButtonKey,
        player: String = "Steve",
        reason: String = "Griefing",
        info: String = "Context",
    ): PlayerCustomClickEvent {
        val response = mock<DialogResponseView>()
        whenever(response.getText(CreateBanDialog.PLAYER_NAME_KEY)).thenReturn(player)
        whenever(response.getText(CreateBanDialog.REASON_KEY)).thenReturn(reason)
        whenever(response.getText(CreateBanDialog.ADDITIONAL_INFO_KEY)).thenReturn(info)
        val connection = mock<PlayerGameConnection>()
        whenever(connection.player).thenReturn(moderator)
        return mock<PlayerCustomClickEvent>().also {
            whenever(it.identifier).thenReturn(identifier)
            whenever(it.dialogResponseView).thenReturn(response)
            whenever(it.commonConnection).thenReturn(connection)
        }
    }
}
