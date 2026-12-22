package com.projectcitybuild.pcbridge.features.mail.hooks.listeners

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.features.mail.domain.repositories.MailRepository
import com.projectcitybuild.pcbridge.features.mail.hooks.dialogs.SendMailDialog
import io.papermc.paper.connection.PlayerGameConnection
import io.papermc.paper.dialog.DialogResponseView
import io.papermc.paper.event.player.PlayerCustomClickEvent
import kotlinx.coroutines.test.runTest
import net.kyori.adventure.dialog.DialogLike
import net.kyori.adventure.key.Key
import org.bukkit.entity.Player
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.io.IOException
import java.util.UUID

class SendMailDialogListenerTest {
    private val repository = mock<MailRepository>()
    private val sender = mock<Player>()
    private val connection = mock<PlayerGameConnection>()
    private val response = mock<DialogResponseView>()
    private val event = mock<PlayerCustomClickEvent>()
    private val senderUUID = UUID.randomUUID()
    private val recipientUUID = UUID.randomUUID()
    private var reshownDialog: List<Any?>? = null
    private val listener = SendMailDialogListener(
        mailRepository = repository,
        createDialog = { name, subject, body, error ->
            reshownDialog = listOf(name, subject, body, error)
            mock<DialogLike>()
        },
    )

    init {
        whenever(event.identifier).thenReturn(SendMailDialog.submitButtonKey)
        whenever(event.dialogResponseView).thenReturn(response)
        whenever(event.commonConnection).thenReturn(connection)
        whenever(connection.player).thenReturn(sender)
        whenever(sender.uniqueId).thenReturn(senderUUID)
        whenever(sender.name).thenReturn("Notch")
        whenever(sender.hasPermission("pcbridge.mail.use")).thenReturn(true)
    }

    @Test
    fun `ignores unrelated dialog clicks`() = runTest {
        submit(recipient = "Steve", subject = "Hi", body = "Hello there")
        whenever(event.identifier).thenReturn(Key.key("pcbridge:other"))

        listener.onPlayerCustomClickEvent(event)

        verify(repository, never()).send(any(), any(), any(), any())
    }

    @Test
    fun `sends trimmed mail`() = runTest {
        submit(recipient = " Steve ", subject = " Hi ", body = " Hello there ")
        whenever(repository.send(senderUUID, "Steve", "Hi", "Hello there")).thenReturn(recipientUUID)

        listener.onPlayerCustomClickEvent(event)

        verify(sender).sendMessage(l10n.mail.mailSent("Steve"))
    }

    @Test
    fun `shows the dialog again with an error when the subject is empty`() = runTest {
        submit(recipient = "Steve", subject = " ", body = "Hello there")

        listener.onPlayerCustomClickEvent(event)

        verify(repository, never()).send(any(), any(), any(), any())
        assertEquals(listOf("Steve", "", "Hello there", l10n.mail.errorSubjectCannotBeEmpty), reshownDialog)
    }

    @Test
    fun `reports a recipient that has never joined`() = runTest {
        submit(recipient = "Steve", subject = "Hi", body = "Hello there")
        whenever(repository.send(senderUUID, "Steve", "Hi", "Hello there"))
            .thenAnswer { throw MailRepository.SendFailure.RecipientNeverJoined() }

        listener.onPlayerCustomClickEvent(event)

        verify(sender).sendMessage(l10n.mail.errorRecipientNeverJoined("Steve"))
        verify(sender, never()).sendMessage(l10n.mail.mailSent("Steve"))
    }

    @Test
    fun `reports when the sender is rate limited`() = runTest {
        submit(recipient = "Steve", subject = "Hi", body = "Hello there")
        whenever(repository.send(senderUUID, "Steve", "Hi", "Hello there"))
            .thenAnswer { throw MailRepository.SendFailure.SendingTooQuickly() }

        listener.onPlayerCustomClickEvent(event)

        verify(sender).sendMessage(l10n.mail.errorSendingTooQuickly)
    }

    @Test
    fun `reports an unexpected failure instead of claiming that the mail was sent`() = runTest {
        submit(recipient = "Steve", subject = "Hi", body = "Hello there")
        whenever(repository.send(senderUUID, "Steve", "Hi", "Hello there"))
            .thenAnswer { throw IOException("offline") }

        listener.onPlayerCustomClickEvent(event)

        verify(sender).sendMessage(l10n.errors.commandUnexpectedError)
        verify(sender, never()).sendMessage(l10n.mail.mailSent("Steve"))
    }

    @Test
    fun `player without permission cannot send mail with a forged dialog click`() = runTest {
        submit(recipient = "Steve", subject = "Hi", body = "Hello there")
        whenever(sender.hasPermission("pcbridge.mail.use")).thenReturn(false)

        listener.onPlayerCustomClickEvent(event)

        verify(repository, never()).send(any(), any(), any(), any())
        verify(sender).sendMessage(l10n.errors.commandErrorNotPermitted)
    }

    private fun submit(
        recipient: String,
        subject: String,
        body: String,
    ) {
        whenever(response.getText(SendMailDialog.RECIPIENT_KEY)).thenReturn(recipient)
        whenever(response.getText(SendMailDialog.SUBJECT_KEY)).thenReturn(subject)
        whenever(response.getText(SendMailDialog.BODY_KEY)).thenReturn(body)
    }
}
