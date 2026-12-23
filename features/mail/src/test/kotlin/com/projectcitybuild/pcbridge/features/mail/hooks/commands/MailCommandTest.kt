package com.projectcitybuild.pcbridge.features.mail.hooks.commands

import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.exceptions.CommandSyntaxException
import com.projectcitybuild.pcbridge.core.datetime.services.DateTimeFormatter
import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MailCategory
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.PlayerMailApiData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.PlayerMailInboxData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.V3PlayersMailIndex200Response
import com.projectcitybuild.pcbridge.features.mail.domain.repositories.MailRepository
import com.projectcitybuild.pcbridge.features.mail.domain.services.MailDateFormatter
import com.projectcitybuild.pcbridge.features.mail.hooks.commands.mail.MailListCommand
import com.projectcitybuild.pcbridge.features.mail.hooks.commands.mail.MailReadCommand
import com.projectcitybuild.pcbridge.features.mail.hooks.commands.mail.MailSendCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.CoroutineScopeCommandTaskExecutor
import io.papermc.paper.command.brigadier.CommandSourceStack
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import net.kyori.adventure.dialog.DialogLike
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Server
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import java.time.ZoneOffset
import java.util.Locale
import java.util.UUID

class MailCommandTest {
    private val plugin = mock<Plugin>()
    private val server = mock<Server>()
    private val repository = mock<MailRepository>()
    private val player = mock<Player>()
    private val source = mock<CommandSourceStack>()
    private val playerId = UUID.randomUUID()
    private val dateFormatter = MailDateFormatter(DateTimeFormatter(Locale.US, ZoneOffset.UTC))

    init {
        whenever(source.sender).thenReturn(player)
        whenever(player.uniqueId).thenReturn(playerId)
        whenever(player.hasPermission(any<String>())).thenReturn(true)
    }

    @Test
    fun `mail without a subcommand lists the inbox`() = runTest {
        whenever(repository.inbox(playerId, null, MailListCommand.PAGE_SIZE))
            .thenReturn(V3PlayersMailIndex200Response(emptyList(), null))

        runCommand(this, "mail")

        verify(player).sendMessage(l10n.mail.noMailFound)
    }

    @Test
    fun `list shows each mail with a click to read it and a link to the next page`() = runTest {
        whenever(repository.inbox(playerId, null, MailListCommand.PAGE_SIZE)).thenReturn(
            V3PlayersMailIndex200Response(
                listOf(
                    inboxMail(id = 5, subject = "New badge", category = MailCategory.system, readAt = null),
                    inboxMail(id = 4, subject = "Server event", category = MailCategory.announcement, readAt = null),
                    inboxMail(id = 3, subject = "Hello", category = MailCategory.direct, readAt = "2026-12-20T11:00:00.000000Z"),
                ),
                nextCursor = "eyJpZCI6M30",
            ),
        )

        runCommand(this, "mail list")

        val message = sentMessage()
        val text = PlainTextComponentSerializer.plainText().serialize(message)
        assertTrue(text.contains("[System] New badge"), text)
        assertTrue(text.contains("[Announcement] Server event"), text)
        assertTrue(text.contains("Hello"), text)
        assertEquals(
            listOf("/mail read 5", "/mail read 4", "/mail read 3", "/mail list eyJpZCI6M30"),
            clickCommands(message),
        )
    }

    @Test
    fun `list passes the cursor to fetch a later page`() = runTest {
        whenever(repository.inbox(playerId, "eyJpZCI6M30", MailListCommand.PAGE_SIZE))
            .thenReturn(V3PlayersMailIndex200Response(emptyList(), null))

        runCommand(this, "mail list eyJpZCI6M30")

        verify(player).sendMessage(l10n.pagination.errorPageNotFound)
    }

    @Test
    fun `read shows the mail content formatted with MiniMessage`() = runTest {
        whenever(repository.read(playerId, 7)).thenReturn(
            PlayerMailApiData(
                id = 7,
                category = MailCategory.direct,
                sender = "Notch",
                subject = "Hi",
                body = "<red>Red text</red> <click:run_command:'/op Notch'>Click</click>",
                readAt = "2026-12-20T11:00:00.000000Z",
                receivedAt = "2026-12-20T10:00:00.000000Z",
            ),
        )

        runCommand(this, "mail read 7")

        val message = sentMessage()
        val text = PlainTextComponentSerializer.plainText().serialize(message)
        assertTrue(text.contains("Notch"), text)
        assertTrue(text.contains("Red text <click:run_command:'/op Notch'>Click</click>"), text)
        assertEquals(listOf("/mail list"), clickCommands(message))
    }

    @Test
    fun `read reports mail that does not exist`() = runTest {
        whenever(repository.read(playerId, 99)).thenReturn(null)

        runCommand(this, "mail read 99")

        verify(player).sendMessage(l10n.errors.commandErrorWithPrefix(l10n.mail.errorMailNotFound))
    }

    @Test
    fun `mail cannot be used without permission`() = runTest {
        whenever(player.hasPermission(any<String>())).thenReturn(false)

        listOf("mail", "mail list", "mail read 7", "mail send Steve").forEach { input ->
            assertThrows<CommandSyntaxException>(input) { runCommand(this, input) }
        }

        verifyNoInteractions(repository)
    }

    @Test
    fun `send opens the mail dialog for the given recipient`() = runTest {
        var dialogRecipient: String? = "not called"
        val dialog = mock<DialogLike>()

        runCommand(
            this,
            "mail send Steve",
            createDialog = { recipient ->
                dialogRecipient = recipient
                dialog
            },
        )

        assertEquals("Steve", dialogRecipient)
        verify(player).showDialog(dialog)
    }

    private fun runCommand(
        scope: TestScope,
        input: String,
        createDialog: (String?) -> DialogLike = { mock() },
    ) {
        val executor = CoroutineScopeCommandTaskExecutor(scope)
        val command = MailCommand(
            MailListCommand(plugin, repository, dateFormatter, executor),
            MailReadCommand(plugin, repository, dateFormatter, executor),
            MailSendCommand(plugin, server, createDialog, executor),
        )
        val dispatcher = CommandDispatcher<CommandSourceStack>()
        dispatcher.root.addChild(command.literal())
        dispatcher.execute(input, source)
        scope.testScheduler.advanceUntilIdle()
    }

    private fun sentMessage(): Component {
        val captor = argumentCaptor<Component>()
        verify(player).sendMessage(captor.capture())
        return captor.firstValue
    }

    private fun clickCommands(component: Component): List<String> {
        val own = component.clickEvent()
            ?.takeIf { it.action() == ClickEvent.Action.RUN_COMMAND }
            ?.let { (it.payload() as ClickEvent.Payload.Text).value() }
        return listOfNotNull(own) + component.children().flatMap(::clickCommands)
    }

    private fun inboxMail(
        id: Int,
        subject: String,
        category: MailCategory,
        readAt: String?,
    ) = PlayerMailInboxData(
        id = id,
        category = category,
        sender = "Staff",
        subject = subject,
        readAt = readAt,
        receivedAt = "2026-12-20T10:00:00.000000Z",
    )
}
