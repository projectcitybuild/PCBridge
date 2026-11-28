package com.projectcitybuild.pcbridge.features.votes

import com.projectcitybuild.pcbridge.core.localconfig.LocalConfigKeyValues
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.SocketTimeoutException
import java.nio.charset.StandardCharsets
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
) {
    private val lock = Any()
    private val connections = ConcurrentHashMap.newKeySet<Socket>()

    @Volatile
    private var serverSocket: ServerSocket? = null

    private var acceptThread: Thread? = null
    private var workers: ThreadPoolExecutor? = null

    val isRunning: Boolean
        get() = serverSocket?.isClosed == false

    val boundPort: Int?
        get() = serverSocket?.localPort

    fun start() {
        if (!config.enabled) return

        synchronized(lock) {
            check(serverSocket == null) { "Votifier server is already started" }

            val host = config.host?.takeIf(String::isNotBlank)
            requireNotNull(host) { "Votifier host is not configured" }
            require(config.port in 1..65535) { "Votifier port must be between 1 and 65535" }

            val keyPair = keyStore.loadOrGenerate()
            val server = ServerSocket()
            var executor: ThreadPoolExecutor? = null
            try {
                server.reuseAddress = true
                server.bind(InetSocketAddress(host, config.port))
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
                val thread = Thread({ acceptConnections(server, keyPair) }, "PCBridge-Votifier-Accept").apply {
                    isDaemon = true
                }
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
                throw failure
            }

            logger.info("Votifier listener started on $host:${server.localPort}")

            if (!isConfiguredToken(config.token)) {
                logger.warning("Votifier v2 is disabled until a shared token is configured")
            }
        }
    }

    suspend fun stop() {
        val (server, accept, executor) =
            synchronized(lock) {
                val currentServer = serverSocket ?: return
                serverSocket = null
                val currentAcceptThread = acceptThread
                acceptThread = null
                val currentWorkers = workers
                workers = null
                Triple(currentServer, currentAcceptThread, currentWorkers)
            }

        withContext(Dispatchers.IO) {
            try {
                server.close()
            } catch (_: IOException) {
                // The socket may already be closed by the accept loop.
            }
            connections.toList().forEach(::closeQuietly)
            executor?.shutdownNow()

            accept?.join(SHUTDOWN_TIMEOUT_MILLIS)
            if (executor != null && !executor.awaitTermination(SHUTDOWN_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)) {
                throw IllegalStateException("Votifier worker threads did not stop in time")
            }
            if (accept?.isAlive == true) {
                throw IllegalStateException("Votifier accept thread did not stop in time")
            }
        }
    }

    private fun acceptConnections(
        server: ServerSocket,
        keyPair: java.security.KeyPair,
    ) {
        while (!server.isClosed) {
            val client = try {
                server.accept()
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
                val executor = workers
                if (executor == null) {
                    connections.remove(client)
                    closeQuietly(client)
                } else {
                    executor.execute {
                        try {
                            handleConnection(client, keyPair)
                        } finally {
                            connections.remove(client)
                            closeQuietly(client)
                        }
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
        keyPair: java.security.KeyPair,
    ) {
        val challenge = VotifierProtocol.newChallenge()
        var isV2 = false
        var output: java.io.OutputStream? = null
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
                onProtocolDetected = { isV2 = it },
            )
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
                    output?.write(V2_ERROR_RESPONSE)
                    output?.flush()
                } catch (_: IOException) {
                    // The client may have closed the connection after an invalid packet.
                }
            }
            if (failure !is SocketException && failure !is SocketTimeoutException) {
                logger.log(Level.WARNING, "Rejected an invalid Votifier connection", failure)
            }
        }
    }

    private fun closeQuietly(socket: Socket) {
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
        val V2_SUCCESS_RESPONSE = "{\"status\":\"ok\"}\r\n".toByteArray(StandardCharsets.UTF_8)
        val V2_ERROR_RESPONSE =
            "{\"status\":\"error\",\"cause\":\"InvalidVote\",\"error\":\"Invalid vote\"}\r\n"
                .toByteArray(StandardCharsets.UTF_8)
    }
}
