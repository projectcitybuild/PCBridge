package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb

import com.projectcitybuild.pcbridge.core.http.logging.StructuredLoggingInterceptor
import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParser
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.BuildHttpService
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.CommandExecutionAuditHttpService
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.ConfigHttpService
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.ConnectionHttpService
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.CosmeticHttpService
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.HomeHttpService
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.ItemTextAuditHttpService
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.LoadoutHttpService
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.MailHttpService
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.MinecraftPlayerNicknameChangeHttpService
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.OpElevateHttpService
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.PlayerHttpService
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.RegisterHttpService
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.ServerAlertHttpService
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.ServerEventHttpService
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.StatsHttpService
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.TeleportHttpService
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.UuidBanHttpService
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.VoteHttpService
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.WarpHttpService
import com.projectcitybuild.pcbridge.core.pcbridgeapi.releaseResources
import io.opentelemetry.api.OpenTelemetry
import okhttp3.OkHttpClient

class PCBHttp(
    private val authToken: String,
    private val baseURL: String,
    private val logger: StructuredLoggingInterceptor?,
    private val openTelemetry: OpenTelemetry,
) : AutoCloseable {
    private val baseClient = OkHttpClient()

    private val client by lazy {
        PCBClientFactory(
            authToken = authToken,
            baseUrl = baseURL,
            logger = logger,
            openTelemetry = openTelemetry,
            baseClient = baseClient,
        ).build()
    }

    /**
     * The server asks for events every few seconds. Without this, these
     * requests fill the log and the traces.
     */
    private val silentClient by lazy {
        PCBClientFactory(
            authToken = authToken,
            baseUrl = baseURL,
            logger = null,
            openTelemetry = null,
            baseClient = baseClient,
        ).build()
    }

    private val responseParser: ResponseParser
        get() = ResponseParser()

    val builds
        get() = BuildHttpService(client, responseParser)

    val config
        get() = ConfigHttpService(client, responseParser)

    val homes
        get() = HomeHttpService(client, responseParser)

    val mail
        get() = MailHttpService(client, responseParser)

    val nicknameChanges
        get() = MinecraftPlayerNicknameChangeHttpService(client, responseParser)

    val connection
        get() = ConnectionHttpService(client, responseParser)

    val players
        get() = PlayerHttpService(client, responseParser)

    val opElevate
        get() = OpElevateHttpService(client, responseParser)

    val commandExecutionAudit
        get() = CommandExecutionAuditHttpService(client, responseParser)

    val itemTextAudit
        get() = ItemTextAuditHttpService(client, responseParser)

    val register
        get() = RegisterHttpService(client, responseParser)

    val stats
        get() = StatsHttpService(client, responseParser)

    val alerts
        get() = ServerAlertHttpService(client)

    val serverEvents
        get() = ServerEventHttpService(silentClient, responseParser)

    val cosmetics
        get() = CosmeticHttpService(client, responseParser)

    val loadouts
        get() = LoadoutHttpService(client, responseParser)

    val teleports
        get() = TeleportHttpService(client, responseParser)

    val votes
        get() = VoteHttpService(client, responseParser)

    val warps
        get() = WarpHttpService(client, responseParser)

    val uuidBans
        get() = UuidBanHttpService(client, responseParser)

    /**
     * Releases the threads and connections. Call this when the engine stops.
     */
    override fun close() = baseClient.releaseResources()
}
