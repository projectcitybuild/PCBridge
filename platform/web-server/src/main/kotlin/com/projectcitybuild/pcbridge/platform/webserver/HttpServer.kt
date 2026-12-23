package com.projectcitybuild.pcbridge.platform.webserver

import com.google.gson.JsonElement
import com.projectcitybuild.pcbridge.platform.webserver.data.HttpServerConfig
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.gson.gson
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.auth.Authentication
import io.ktor.server.auth.UserIdPrincipal
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.bearer
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.netty.NettyApplicationEngine
import io.ktor.server.plugins.calllogging.CallLogging
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.slf4j.LoggerFactory
import org.slf4j.event.Level
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class HttpServer(
    private val config: HttpServerConfig,
    private val webhookRoutes: List<WebhookRoute>,
    webhookDelegate: WebhookDelegate,
) {
    init {
        val duplicates = webhookRoutes.groupBy { it.path }.filterValues { it.size > 1 }.keys
        require(duplicates.isEmpty()) { "More than one webhook uses the same path: $duplicates" }
    }

    @Volatile
    private var server: EmbeddedServer<NettyApplicationEngine, NettyApplicationEngine.Configuration>? = null
    private val ingress = WebhookIngress(webhookDelegate)

    private val log
        get() = LoggerFactory.getLogger("com.projectcitybuild.pcbridge.webserver")

    /**
     * Starts the server. Netty blocks its caller, thus this does not run on the
     * thread of the caller.
     *
     * If the caller is cancelled, the server can be active. Call [stop] then.
     */
    suspend fun start() {
        require(config.authToken != "REPLACE_WITH_A_RANDOM_SECRET") {
            "web_server.token in config.json still uses the default placeholder. " +
                "Replace it with a unique secret before starting the web server"
        }
        require(config.authToken.isNotBlank()) {
            "Set web_server.token in config.json to a non-empty secret before starting the web server"
        }

        log.info("Starting web server at ${config.host}:${config.port}")

        if (config.host == "127.0.0.1") {
            log.info("Web server will only be accessible locally")
        }

        check(server == null) { "HTTP server is already started" }
        ingress.quiesce()
        val candidate = embeddedServer(Netty, port = config.port, host = config.host) {
            configureLogging()
            configureContentNegotiation()
            configureAuthentication(authToken = config.authToken)
            configureRouting(webhookRoutes, ingress)
        }
        withContext(Dispatchers.IO) { launch(candidate) }
    }

    private fun launch(candidate: EmbeddedServer<NettyApplicationEngine, NettyApplicationEngine.Configuration>) {
        try {
            candidate.start(wait = false)
            server = candidate
        } catch (failure: Throwable) {
            try {
                candidate.stop(gracePeriodMillis = 0, timeoutMillis = 5_000)
            } catch (cleanupFailure: Throwable) {
                failure.addSuppressed(cleanupFailure)
            }
            throw failure
        }
    }

    fun acceptIngress() {
        check(server != null) { "HTTP server must be started before accepting ingress" }
        ingress.markReady()
    }

    /**
     * Refuses new webhooks, waits for the webhooks that are in progress, and
     * then stops the server.
     *
     * Do not block the server thread here: a webhook that is in progress can
     * need that thread to complete.
     */
    suspend fun stop() {
        log.info("Stopping web server")
        ingress.quiesce()
        val running = server ?: return

        if (withTimeoutOrNull(DRAIN_TIMEOUT) { ingress.awaitIdle() } == null) {
            log.warn("A webhook did not complete in $DRAIN_TIMEOUT. Stopping the web server.")
        }
        withContext(NonCancellable + Dispatchers.IO) {
            running.stop(
                gracePeriodMillis = QUIET_PERIOD.inWholeMilliseconds,
                timeoutMillis = STOP_TIMEOUT.inWholeMilliseconds,
            )
        }
        server = null
    }

    val isReady: Boolean
        get() = server != null && ingress.isReady

    private companion object {
        val DRAIN_TIMEOUT = 1_500.milliseconds

        /**
         * Netty always waits for this time, two times. No engine runs in a hot
         * reload during that time, thus keep it short. It lets the server send
         * the last responses.
         */
        val QUIET_PERIOD = 100.milliseconds
        val STOP_TIMEOUT = 2.seconds
    }
}

fun Application.configureLogging() {
    install(CallLogging) {
        level = Level.INFO // Logs calls as info level
    }
}

fun Application.configureContentNegotiation() {
    install(ContentNegotiation) {
        gson()
    }
}

fun Application.configureAuthentication(authToken: String) {
    install(Authentication) {
        bearer("token") {
            authenticate { credentials ->
                if (credentials.token == authToken) {
                    UserIdPrincipal("pcb-web")
                } else {
                    null
                }
            }
        }
    }
}

fun Application.configureRouting(
    webhookRoutes: List<WebhookRoute>,
    webhookDelegate: WebhookDelegate,
) {
    routing {
        authenticate("token") {
            webhookRoutes.forEach { webhook(it, webhookDelegate) }
        }
    }
}

private fun Route.webhook(
    route: WebhookRoute,
    delegate: WebhookDelegate,
) {
    post(route.path) {
        val event = try {
            route.parse(call.receive<JsonElement>())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            call.application.environment.log.info("Bad Request (${route.path}): ${e.message}")
            call.respond(HttpStatusCode.BadRequest, "Invalid request body")
            return@post
        }
        delegate.handle(event)
        call.respond(HttpStatusCode.OK)
    }
}
