package com.projectcitybuild.pcbridge.features.votes.domain.services

import com.projectcitybuild.pcbridge.core.localconfig.LocalConfigKeyValues
import com.projectcitybuild.pcbridge.features.votes.domain.data.Vote
import com.projectcitybuild.pcbridge.runtime.lifecycle.ServerSocketHandover
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.DataInputStream
import java.io.IOException
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.SocketTimeoutException
import java.nio.charset.StandardCharsets
import java.security.KeyPair
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.logging.Level
import java.util.logging.Logger

class VoteServer(
    private val config: LocalConfigKeyValues.Votifier,
    private val keyStore: VotifierKeyStore,
    private val voteHandler: suspend (Vote) -> Unit,
    private val logger: Logger,
    private val onStart: () -> Unit = {},
    private val onStop: suspend () -> Unit = {},
    private val socketHandover: ServerSocketHandover? = null,
) {
    private val lock = Any()
    private val connections = ConcurrentHashMap.newKeySet<Socket>()

    @Volatile
    private var serverSocket: ServerSocket? = null

    private var acceptThread: Thread? = null
    private var workers: ThreadPoolExecutor? = null
    private var handlerStarted = false

    val isRunning: Boolean
        get() = serverSocket?.isClosed == false

    val boundPort: Int?
        get() = serverSocket?.localPort

    fun start() {
        synchronized(lock) {
            check(serverSocket == null && !handlerStarted) { "Votifier server is already started" }
            if (!config.enabled) {
                onStart()
                handlerStarted = true
                logger.info("Votifier listener is disabled; pending votes will still be retried")
                return
            }

            val host = config.host?.takeIf(String::isNotBlank)
            requireNotNull(host) { "Votifier host is not configured" }
            require(config.port in 1..65535) { "Votifier port must be between 1 and 65535" }

            val keyPair = keyStore.loadOrGenerate()
            val address = InetSocketAddress(host, config.port)
            val retained = takeSocket(address)
            val server = retained ?: ServerSocket()
            var executor: ThreadPoolExecutor? = null
            try {
                if (retained == null) {
                    server.reuseAddress = true
                    server.bind(address)
                }
                // The accept thread must find out that the server stops, also if
                // the socket stays open.
                server.soTimeout = ACCEPT_POLL_MILLIS
                val workerPool = ThreadPoolExecutor(
                    CONNECTION_WORKERS,
                    CONNECTION_WORKERS,
                    0L,
                    TimeUnit.MILLISECONDS,
                    ArrayBlockingQueue(CONNECTION_QUEUE_SIZE),
                    { task ->
                        Thread(task, "PCBridge-Votifier-Worker").apply { isDaemon = true }
                    },
                    ThreadPoolExecutor.AbortPolicy(),
                )
                executor = workerPool
                val thread = Thread({ acceptConnections(server, keyPair, workerPool) }, "PCBridge-Votifier-Accept").apply {
                    isDaemon = true
                }
                onStart()
                handlerStarted = true
                serverSocket = server
                workers = workerPool
                acceptThread = thread
                thread.start()
            } catch (failure: Throwable) {
                serverSocket = null
                workers = null
                acceptThread = null
                executor?.shutdownNow()
                try {
                    server.close()
                } catch (closeFailure: IOException) {
                    failure.addSuppressed(closeFailure)
                }
                if (handlerStarted) {
                    try {
                        runBlocking { onStop() }
                    } catch (stopFailure: Throwable) {
                        failure.addSuppressed(stopFailure)
                    } finally {
                        handlerStarted = false
                    }
                }
                throw failure
            }

            logger.info("Votifier listener started on $host:${server.localPort}")

            if (!isConfiguredToken(config.token)) {
                logger.warning("Votifier v2 is disabled until a shared token is configured")
            }
        }
    }

    /**
     * Takes the socket of the previous engine, if it has the same [address].
     */
    private fun takeSocket(address: InetSocketAddress): ServerSocket? {
        val socket = socketHandover?.take(SOCKET_KEY) ?: return null
        if (!socket.isClosed && socket.localSocketAddress == address) return socket
        closeQuietly(socket)
        return null
    }

    /**
     * @param keepSocket Gives the open socket to the next engine. Vote sites
     * usually do not try again, thus they must be able to connect at all times.
     */
    suspend fun stop(keepSocket: Boolean = false) {
        val (server, accept, executor) =
            synchronized(lock) {
                if (serverSocket == null && !handlerStarted) return
                val currentServer = serverSocket
                serverSocket = null
                val currentAcceptThread = acceptThread
                acceptThread = null
                val currentWorkers = workers
                workers = null
                Triple(currentServer, currentAcceptThread, currentWorkers)
            }

        withContext(Dispatchers.IO) {
            var shutdownFailure: Throwable? = null
            try {
                val handover = socketHandover.takeIf { keepSocket }
                if (handover == null) server?.let(::closeQuietly)
                // The accept thread can still accept a connection, thus the
                // workers stop after it.
                accept?.join(SHUTDOWN_TIMEOUT_MILLIS)
                executor?.shutdown()
                if (handover != null && executor?.awaitTermination(HANDOVER_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS) == false) {
                    // No engine is active until this function returns. The next
                    // engine delivers the votes that are in the outbox.
                    executor.shutdownNow()
                }
                connections.toList().forEach(::closeQuietly)

                if (server != null && handover != null) {
                    if (accept?.isAlive == true) closeQuietly(server) else handover.give(SOCKET_KEY, server)
                }
                if (executor != null && !executor.awaitTermination(SHUTDOWN_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)) {
                    executor.shutdownNow()
                    if (!executor.awaitTermination(SHUTDOWN_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)) {
                        shutdownFailure = IllegalStateException("Votifier worker threads did not stop in time")
                    }
                }
                if (accept?.isAlive == true) {
                    val failure = IllegalStateException("Votifier accept thread did not stop in time")
                    shutdownFailure?.addSuppressed(failure) ?: run { shutdownFailure = failure }
                }
            } catch (failure: Throwable) {
                shutdownFailure?.addSuppressed(failure) ?: run { shutdownFailure = failure }
            }
            if (handlerStarted) {
                try {
                    onStop()
                } catch (failure: Throwable) {
                    shutdownFailure?.addSuppressed(failure) ?: run { shutdownFailure = failure }
                } finally {
                    handlerStarted = false
                }
            }
            shutdownFailure?.let { throw it }
        }
    }

    private fun acceptConnections(
        server: ServerSocket,
        keyPair: KeyPair,
        executor: ThreadPoolExecutor,
    ) {
        while (serverSocket === server && !server.isClosed) {
            val client = try {
                server.accept()
            } catch (_: SocketTimeoutException) {
                continue
            } catch (failure: SocketException) {
                if (server.isClosed) return
                logger.log(Level.WARNING, "Votifier accept failed", failure)
                continue
            } catch (failure: IOException) {
                if (server.isClosed) return
                logger.log(Level.WARNING, "Votifier accept failed", failure)
                continue
            }

            try {
                client.soTimeout = CONNECTION_TIMEOUT_MILLIS
                client.tcpNoDelay = true
            } catch (failure: SocketException) {
                closeQuietly(client)
                if (server.isClosed) return
                logger.log(Level.WARNING, "Could not configure Votifier connection", failure)
                continue
            }

            connections.add(client)
            try {
                executor.execute {
                    try {
                        handleConnection(client, keyPair)
                    } finally {
                        connections.remove(client)
                        closeQuietly(client)
                    }
                }
            } catch (_: RejectedExecutionException) {
                connections.remove(client)
                closeQuietly(client)
            }
        }
    }

    private fun handleConnection(
        client: Socket,
        keyPair: KeyPair,
    ) {
        val challenge = VotifierProtocol.newChallenge()
        var isV2 = false
        var protocolDetected = false
        var voteParsed = false
        var output: OutputStream? = null
        try {
            val connectionOutput = client.getOutputStream()
            output = connectionOutput
            connectionOutput.write(VotifierProtocol.greeting(challenge))
            connectionOutput.flush()

            val vote = VotifierProtocol.readVote(
                input = DataInputStream(client.getInputStream()),
                privateKey = keyPair.private,
                challenge = challenge,
                token = config.token,
                onProtocolDetected = {
                    isV2 = it
                    protocolDetected = true
                },
            )
            voteParsed = true
            runBlocking {
                voteHandler(vote)
            }
            if (isV2) {
                connectionOutput.write(V2_SUCCESS_RESPONSE)
                connectionOutput.flush()
            }
        } catch (failure: Exception) {
            if (isV2) {
                try {
                    output?.write(if (voteParsed) V2_NOT_ACCEPTED_RESPONSE else V2_ERROR_RESPONSE)
                    output?.flush()
                } catch (_: IOException) {
                    // The client may have closed the connection after an invalid packet.
                }
            }
            if (failure !is SocketException && failure !is SocketTimeoutException) {
                val protocol = if (protocolDetected) {
                    if (isV2) "v2" else "v1"
                } else {
                    "unknown protocol"
                }
                val detail = failure.message
                    ?.takeIf(String::isNotBlank)
                    ?.let { ": $it" }
                    .orEmpty()
                logger.warning(
                    "Rejected a Votifier $protocol connection from ${client.inetAddress.hostAddress} " +
                        "(${failure.javaClass.simpleName}$detail)",
                )
            }
        }
    }

    private fun closeQuietly(socket: Closeable) {
        try {
            socket.close()
        } catch (_: IOException) {
            // The connection is already closed.
        }
    }

    private fun isConfiguredToken(token: String?): Boolean = token != null &&
        token.isNotBlank() && token != "REPLACE_WITH_A_RANDOM_SECRET"

    private companion object {
        const val CONNECTION_WORKERS = 8
        const val CONNECTION_QUEUE_SIZE = 32
        const val CONNECTION_TIMEOUT_MILLIS = 5000
        const val SHUTDOWN_TIMEOUT_MILLIS = 5000L
        const val HANDOVER_TIMEOUT_MILLIS = 1000L
        const val ACCEPT_POLL_MILLIS = 50
        const val SOCKET_KEY = "votes.votifier-socket.v1"
        val V2_SUCCESS_RESPONSE = "{\"status\":\"ok\"}\r\n".toByteArray(StandardCharsets.UTF_8)
        val V2_ERROR_RESPONSE =
            "{\"status\":\"error\",\"cause\":\"InvalidVote\",\"error\":\"Invalid vote\"}\r\n"
                .toByteArray(StandardCharsets.UTF_8)
        val V2_NOT_ACCEPTED_RESPONSE =
            "{\"status\":\"error\",\"cause\":\"VoteNotAccepted\",\"error\":\"Vote not accepted\"}\r\n"
                .toByteArray(StandardCharsets.UTF_8)
    }
}
