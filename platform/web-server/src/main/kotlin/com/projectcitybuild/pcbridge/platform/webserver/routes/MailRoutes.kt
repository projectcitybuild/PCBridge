package com.projectcitybuild.pcbridge.platform.webserver.routes

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MailCategory
import com.projectcitybuild.pcbridge.platform.webserver.WebhookDelegate
import com.projectcitybuild.pcbridge.platform.webserver.data.WebhookEvent
import com.projectcitybuild.pcbridge.platform.webserver.data.requests.MailReceivedRequest
import com.projectcitybuild.pcbridge.platform.webserver.utils.uuidFromAnyString
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.post

/**
 * PCB tells the server that players received mail, so that online players can be told
 */
fun Route.mailReceivedRoute(delegate: WebhookDelegate) {
    post("events/mail/received") {
        val body = try {
            call.receive<MailReceivedRequest>()
        } catch (e: Exception) {
            call.application.environment.log.info("Bad Request: ${e.message}")
            call.respond(HttpStatusCode.BadRequest, "Invalid request body")
            return@post
        }
        val category = MailCategory.decode(body.category)
        if (body.playerUuids.isNullOrEmpty() || category == null || body.sender == null) {
            call.respond(HttpStatusCode.BadRequest, "Invalid request body")
            return@post
        }
        val uuids = try {
            body.playerUuids.map(::uuidFromAnyString)
        } catch (e: Exception) {
            call.respond(HttpStatusCode.BadRequest, "Invalid UUID")
            return@post
        }
        call.application.environment.log.info("Players received mail (count: ${uuids.size})")
        delegate.handle(
            WebhookEvent.PlayerMailReceived(
                playerUUIDs = uuids,
                category = category,
                senderName = body.sender,
            ),
        )
        call.respond(HttpStatusCode.OK)
    }
}
