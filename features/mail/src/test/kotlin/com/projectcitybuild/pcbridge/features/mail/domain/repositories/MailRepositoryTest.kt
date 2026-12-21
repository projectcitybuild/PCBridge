package com.projectcitybuild.pcbridge.features.mail.domain.repositories

import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParserError
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.MailHttpService
import com.projectcitybuild.pcbridge.runtime.playerlookup.PlayerLookup
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import retrofit2.HttpException
import retrofit2.Response
import java.util.UUID

class MailRepositoryTest {
    private val mailHttpService = mock<MailHttpService>()
    private val playerLookup = mock<PlayerLookup>()
    private val repository = MailRepository(mailHttpService, playerLookup)
    private val senderUUID = UUID.randomUUID()
    private val recipientUUID = UUID.randomUUID()

    @Test
    fun `send resolves the recipient name and returns their UUID`() = runTest {
        whenever(playerLookup.findUuid("Steve")).thenReturn(recipientUUID)

        val result = repository.send(senderUUID, "Steve", "Hi", "Hello")

        assertEquals(recipientUUID, result)
        verify(mailHttpService).send(senderUUID, recipientUUID, "Hi", "Hello")
    }

    @Test
    fun `send fails without an API call when the recipient name does not exist`() = runTest {
        whenever(playerLookup.findUuid("Nobody")).thenReturn(null)

        assertThrows<MailRepository.SendFailure.RecipientNotFound> {
            repository.send(senderUUID, "Nobody", "Hi", "Hello")
        }
        verify(mailHttpService, never()).send(any(), any(), any(), any())
    }

    @Test
    fun `send fails when the recipient has never joined`() = runTest {
        whenever(playerLookup.findUuid("Steve")).thenReturn(recipientUUID)
        whenever(mailHttpService.send(senderUUID, recipientUUID, "Hi", "Hello"))
            .thenAnswer { throw ResponseParserError.NotFound(null) }

        assertThrows<MailRepository.SendFailure.RecipientNeverJoined> {
            repository.send(senderUUID, "Steve", "Hi", "Hello")
        }
    }

    @Test
    fun `send fails when the sender is rate limited`() = runTest {
        whenever(playerLookup.findUuid("Steve")).thenReturn(recipientUUID)
        whenever(mailHttpService.send(senderUUID, recipientUUID, "Hi", "Hello"))
            .thenThrow(HttpException(Response.error<Any>(429, "".toResponseBody())))

        assertThrows<MailRepository.SendFailure.SendingTooQuickly> {
            repository.send(senderUUID, "Steve", "Hi", "Hello")
        }
    }

    @Test
    fun `read returns null when the mail does not belong to the player`() = runTest {
        whenever(mailHttpService.read(senderUUID, 5)).thenAnswer { throw ResponseParserError.NotFound(null) }

        assertNull(repository.read(senderUUID, 5))
    }
}
