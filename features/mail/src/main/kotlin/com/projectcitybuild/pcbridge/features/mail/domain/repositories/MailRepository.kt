package com.projectcitybuild.pcbridge.features.mail.domain.repositories

import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParserError
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.PlayerMailApiData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.V3PlayersMailIndex200Response
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.MailHttpService
import com.projectcitybuild.pcbridge.runtime.playerlookup.PlayerLookup
import retrofit2.HttpException
import java.util.UUID

class MailRepository(
    private val mailHttpService: MailHttpService,
    private val playerLookup: PlayerLookup,
) {
    sealed class SendFailure : Exception() {
        class RecipientNotFound : SendFailure()

        class RecipientNeverJoined : SendFailure()

        class SendingTooQuickly : SendFailure()
    }

    suspend fun inbox(
        playerUUID: UUID,
        cursor: String?,
        perPage: Int,
    ): V3PlayersMailIndex200Response = mailHttpService.inbox(
        playerUUID = playerUUID,
        perPage = perPage,
        cursor = cursor,
    )

    suspend fun unreadCount(playerUUID: UUID): Int = mailHttpService.unreadCount(playerUUID)

    /**
     * Gets the full content of a mail and sets it as read.
     *
     * @return The mail, or null if the player does not have a mail with this id
     */
    suspend fun read(
        playerUUID: UUID,
        mailId: Int,
    ): PlayerMailApiData? = try {
        mailHttpService.read(playerUUID, mailId)
    } catch (_: ResponseParserError.NotFound) {
        null
    }

    /**
     * Sends a direct mail to the player with the given name.
     *
     * @return The UUID of the recipient
     * @throws SendFailure if the mail cannot be sent to the recipient
     */
    suspend fun send(
        senderUUID: UUID,
        recipientName: String,
        subject: String,
        body: String,
    ): UUID {
        val recipientUUID =
            playerLookup.findUuid(recipientName)
                ?: throw SendFailure.RecipientNotFound()

        try {
            mailHttpService.send(
                senderUUID = senderUUID,
                recipientUUID = recipientUUID,
                subject = subject,
                body = body,
            )
        } catch (_: ResponseParserError.NotFound) {
            // The sender is online, so a missing player is always the recipient
            throw SendFailure.RecipientNeverJoined()
        } catch (e: HttpException) {
            if (e.code() == 429) throw SendFailure.SendingTooQuickly()
            throw e
        }
        return recipientUUID
    }
}
