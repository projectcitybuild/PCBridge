package com.projectcitybuild.pcbridge.platform.webserver.routes

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.GameIPBan
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayer
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerBanData
import com.projectcitybuild.pcbridge.platform.webserver.WebhookDelegate
import com.projectcitybuild.pcbridge.platform.webserver.data.WebhookEvent
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.post

private val gson = Gson()

fun Route.uuidBanRoute(delegate: WebhookDelegate) {
    post("events/ban/uuid") {
        val event = try {
            call.receive<JsonObject>().toUuidBanRequested()
        } catch (e: Exception) {
            e.printStackTrace()
            throw e
        }
        call.application.environment.log.info("Banning player: ${event.bannedPlayer?.uuid}")
        delegate.handle(event)
        call.respond(HttpStatusCode.OK)
    }
}

/**
 * PCB adds the banned player to the ban. The ban schema of the specification
 * does not have this field, thus read it separately.
 */
private fun JsonObject.toUuidBanRequested() = WebhookEvent.UUIDBanRequested(
    ban = gson.fromJson(this, MinecraftPlayerBanData::class.java),
    bannedPlayer = gson.fromJson(get("banned_player"), MinecraftPlayer::class.java),
)

fun Route.ipBanRoute(delegate: WebhookDelegate) {
    post("events/ban/ip") {
        val ban = try {
            call.receive<GameIPBan>()
        } catch (e: Exception) {
            e.printStackTrace()
            throw e
        }
        call.application.environment.log.info("Banning ip: ${ban.ipAddress}")
        delegate.handle(WebhookEvent.IPBanRequested(ban))
        call.respond(HttpStatusCode.OK)
    }
}
