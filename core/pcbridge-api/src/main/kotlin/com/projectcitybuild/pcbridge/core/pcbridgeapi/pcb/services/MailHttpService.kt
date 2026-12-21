package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services

import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParser
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.V3PlayersMailStoreRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.requests.pcb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.Retrofit
import java.util.UUID

class MailHttpService(
    private val retrofit: Retrofit,
    private val responseParser: ResponseParser,
) {
    suspend fun inbox(
        playerUUID: UUID,
        perPage: Int,
        cursor: String?,
    ) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().getMailInbox(
                playerUUID = playerUUID.toString(),
                perPage = perPage,
                cursor = cursor,
            )
        }
    }

    suspend fun unreadCount(playerUUID: UUID) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().getUnreadMailCount(playerUUID.toString())
        }.count
    }

    /**
     * Gets the full content of a mail and sets it as read
     */
    suspend fun read(
        playerUUID: UUID,
        mailId: Int,
    ) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().markMailRead(
                playerUUID = playerUUID.toString(),
                mailId = mailId,
            )
        }
    }

    suspend fun send(
        senderUUID: UUID,
        recipientUUID: UUID,
        subject: String,
        body: String,
    ) = withContext(Dispatchers.IO) {
        responseParser.parse {
            retrofit.pcb().sendMail(
                senderUUID = senderUUID.toString(),
                mail = V3PlayersMailStoreRequest(
                    recipientUuid = recipientUUID.toString(),
                    subject = subject,
                    body = body,
                ),
            )
        }
    }
}
