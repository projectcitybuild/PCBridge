package com.projectcitybuild.pcbridge.features.votes

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.projectcitybuild.pcbridge.core.localconfig.LocalConfigKeyValues
import com.projectcitybuild.pcbridge.features.votes.domain.data.Vote
import com.projectcitybuild.pcbridge.features.votes.domain.services.VoteServer
import com.projectcitybuild.pcbridge.features.votes.domain.services.VotifierKeyStore
import com.projectcitybuild.pcbridge.features.votes.domain.services.VotifierProtocol
import com.projectcitybuild.pcbridge.runtime.lifecycle.ServerSocketHandover
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.security.KeyPair
import java.util.Base64
import java.util.UUID
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.logging.Handler
import java.util.logging.Level
import java.util.logging.LogRecord
import java.util.logging.Logger
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

class VoteServerTest {
    @TempDir
    lateinit var temporaryDirectory: Path

    @Test
    fun `disabled listener does not bind or generate key files`() = runBlocking {
        val dataDirectory = temporaryDirectory.resolve("disabled")
        val server = createServer(enabled = false, dataDirectory = dataDirectory)

        server.start()
        server.stop()

        assertFalse(server.isRunning)
        assertFalse(Files.exists(dataDirectory.resolve("votifier")))
    }

    @Test
    fun `v1 client receives greeting and valid RSA vote reaches processor`() = runBlocking {
        val dataDirectory = temporaryDirectory.resolve("v1")
        val keyPair = VotifierKeyStore(dataDirectory.resolve("votifier")).loadOrGenerate()
        val (server, receivedVotes) = createStartedServer(dataDirectory)
        try {
            connect(server).use { socket ->
                val greeting = socket.reader().readLine()
                assertTrue(greeting.matches(Regex("VOTIFIER 2 \\S+")))
                socket.outputStream.write(encryptV1(keyPair, "VOTE\nExampleVoteSite\nExamplePlayer\n203.0.113.10\n1735689600"))
                socket.outputStream.flush()

                assertEquals(
                    Vote("ExampleVoteSite", "ExamplePlayer", "203.0.113.10", 1735689600000),
                    receivedVotes.poll(2, TimeUnit.SECONDS),
                )
            }
        } finally {
            server.stop()
        }
    }

    @Test
    fun `v1 invalid RSA packet is rejected without affecting later clients`() = runBlocking {
        val (server, receivedVotes) = createStartedServer(temporaryDirectory.resolve("invalid-v1-rsa"))
        try {
            connect(server).use { socket ->
                assertTrue(socket.reader().readLine().startsWith("VOTIFIER 2 "))
                socket.outputStream.write(ByteArray(VotifierProtocol.V1_PAYLOAD_SIZE))
                socket.outputStream.flush()
                assertEquals(-1, socket.getInputStream().read())
            }
            assertNull(receivedVotes.poll(100, TimeUnit.MILLISECONDS))

            connect(server).use { socket ->
                assertTrue(socket.reader().readLine().startsWith("VOTIFIER 2 "))
                socket.outputStream.write(
                    encryptV1(
                        VotifierKeyStore(temporaryDirectory.resolve("invalid-v1-rsa/votifier")).loadOrGenerate(),
                        "NOTVOTE\nExampleVoteSite\nExamplePlayer\n203.0.113.10\n1735689600",
                    ),
                )
                socket.outputStream.flush()
                assertEquals(-1, socket.getInputStream().read())
            }
            assertNull(receivedVotes.poll(100, TimeUnit.MILLISECONDS))
        } finally {
            server.stop()
        }
    }

    @Test
    fun `NuVotifier compatible v2 framed vote authenticates and receives success response`() = runBlocking {
        val token = "shared-vote-token"
        val (server, receivedVotes) = createStartedServer(temporaryDirectory.resolve("v2"), token)
        try {
            connect(server).use { socket ->
                val greeting = socket.reader().readLine()
                val challenge = greeting.split(' ').getOrNull(2)
                assertTrue(greeting.startsWith("VOTIFIER 2 "))
                requireNotNull(challenge)

                socket.outputStream.write(encodeV2(challenge, token))
                socket.outputStream.flush()

                val response = JsonParser.parseString(socket.reader().readLine()).asJsonObject
                assertEquals("ok", response.get("status").asString)
                assertEquals(
                    Vote("ExampleVoteSite", "ExamplePlayer", "203.0.113.10", 1735689600000),
                    receivedVotes.poll(2, TimeUnit.SECONDS),
                )
            }
        } finally {
            server.stop()
        }
    }

    @Test
    fun `invalid v2 signature is rejected without affecting later connections`() = runBlocking {
        val token = "shared-vote-token"
        val logRecords = LinkedBlockingQueue<LogRecord>()
        val logHandler = object : Handler() {
            override fun publish(record: LogRecord) {
                logRecords.offer(record)
            }

            override fun flush() = Unit

            override fun close() = Unit
        }
        val logger = Logger.getLogger("VoteServerTest.${UUID.randomUUID()}").apply {
            useParentHandlers = false
            level = Level.ALL
            addHandler(logHandler)
        }
        val (server, receivedVotes) = createStartedServer(
            temporaryDirectory.resolve("invalid-v2"),
            token,
            logger = logger,
        )
        logRecords.clear()
        try {
            connect(server).use { socket ->
                val challenge = socket
                    .reader()
                    .readLine()
                    .split(' ')
                    .last()
                socket.outputStream.write(encodeV2(challenge, "incorrect-token"))
                socket.outputStream.flush()

                val response = JsonParser.parseString(socket.reader().readLine()).asJsonObject
                assertEquals("error", response.get("status").asString)
            }
            val rejectionLog = logRecords.poll(2, TimeUnit.SECONDS) ?: error("Expected a Votifier rejection log")
            assertTrue(rejectionLog.message.contains("Votifier v2 connection from 127.0.0.1"))
            assertTrue(rejectionLog.message.contains("Invalid Votifier v2 signature"))
            assertFalse(rejectionLog.message.contains("incorrect-token"))
            assertNull(receivedVotes.poll(100, TimeUnit.MILLISECONDS))

            connect(server).use { socket ->
                val challenge = socket
                    .reader()
                    .readLine()
                    .split(' ')
                    .last()
                socket.outputStream.write(encodeV2(challenge, token))
                socket.outputStream.flush()
                assertEquals(
                    "ok",
                    JsonParser
                        .parseString(socket.reader().readLine())
                        .asJsonObject
                        .get("status")
                        .asString,
                )
            }
            assertEquals("ExamplePlayer", receivedVotes.poll(2, TimeUnit.SECONDS)?.username)
        } finally {
            server.stop()
            logger.removeHandler(logHandler)
        }
    }

    @Test
    fun `invalid v2 challenge and malformed frame are rejected`() = runBlocking {
        val token = "shared-vote-token"
        val (server, receivedVotes) = createStartedServer(temporaryDirectory.resolve("invalid-v2-challenge"), token)
        try {
            connect(server).use { socket ->
                val challenge = socket
                    .reader()
                    .readLine()
                    .split(' ')
                    .last()
                socket.outputStream.write(encodeV2(challenge, token, payloadChallenge = "incorrect"))
                socket.outputStream.flush()
                assertEquals(
                    "error",
                    JsonParser
                        .parseString(socket.reader().readLine())
                        .asJsonObject
                        .get("status")
                        .asString,
                )
            }
            connect(server).use { socket ->
                socket.reader().readLine()
                socket.outputStream.write(
                    ByteBuffer
                        .allocate(4)
                        .putShort(VotifierProtocol.V2_MAGIC.toShort())
                        .putShort(0)
                        .array(),
                )
                socket.outputStream.flush()
                assertEquals(
                    "error",
                    JsonParser
                        .parseString(socket.reader().readLine())
                        .asJsonObject
                        .get("status")
                        .asString,
                )
            }
            assertNull(receivedVotes.poll(100, TimeUnit.MILLISECONDS))
        } finally {
            server.stop()
        }
    }

    @Test
    fun `v2 handler failure does not receive a success acknowledgement`() = runBlocking {
        val port = availablePort()
        val server = createServer(
            enabled = true,
            dataDirectory = temporaryDirectory.resolve("handler-failure"),
            token = "shared-vote-token",
            port = port,
            voteHandler = { throw IllegalStateException("API unavailable") },
        )
        server.start()
        try {
            connect(server).use { socket ->
                val challenge = socket
                    .reader()
                    .readLine()
                    .split(' ')
                    .last()
                socket.outputStream.write(encodeV2(challenge, "shared-vote-token"))
                socket.outputStream.flush()

                assertEquals(
                    "error",
                    JsonParser
                        .parseString(socket.reader().readLine())
                        .asJsonObject
                        .get("status")
                        .asString,
                )
            }
        } finally {
            server.stop()
        }
    }

    @Test
    fun `shutdown closes idle client and releases listening socket`() = runBlocking {
        val (server, _) = createStartedServer(temporaryDirectory.resolve("shutdown"))
        val socket = connect(server)

        assertTrue(socket.reader().readLine().startsWith("VOTIFIER 2 "))
        server.stop()

        assertFalse(server.isRunning)
        val clientClosed =
            try {
                socket.getInputStream().read() == -1
            } catch (_: java.io.IOException) {
                true
            }
        assertTrue(clientClosed)
        socket.close()
    }

    @Test
    fun `idle connections time out`() = runBlocking {
        val (server, _) = createStartedServer(temporaryDirectory.resolve("timeout"))
        val socket = connect(server).apply { soTimeout = 7000 }
        try {
            val reader = socket.reader()
            assertTrue(reader.readLine().startsWith("VOTIFIER 2 "))

            assertEquals(-1, reader.read())
        } finally {
            socket.close()
            server.stop()
        }
    }

    private fun createStartedServer(
        dataDirectory: Path,
        token: String = "shared-vote-token",
        logger: Logger = Logger.getLogger("VoteServerTest").apply { useParentHandlers = false },
    ): Pair<VoteServer, LinkedBlockingQueue<Vote>> {
        val port = availablePort()
        val receivedVotes = LinkedBlockingQueue<Vote>()
        val server = createServer(
            enabled = true,
            dataDirectory = dataDirectory,
            token = token,
            port = port,
            receivedVotes = receivedVotes,
            logger = logger,
        )
        server.start()
        assertEquals(port, server.boundPort)
        return server to receivedVotes
    }

    private class FakeSocketHandover : ServerSocketHandover {
        private val sockets = mutableMapOf<String, ServerSocket>()

        override fun give(
            key: String,
            socket: ServerSocket,
        ) {
            sockets[key] = socket
        }

        override fun take(key: String) = sockets.remove(key)
    }

    /**
     * Vote sites usually do not try again. If the port refuses the connection,
     * the player does not get the reward.
     */
    @Test
    fun `a vote that arrives during a hot reload gets to the next engine`() = runBlocking {
        val token = "shared-vote-token"
        val port = availablePort()
        val dataDirectory = temporaryDirectory.resolve("handover")
        val handover = FakeSocketHandover()
        val old = createServer(true, dataDirectory, token, port, socketHandover = handover)
        val receivedVotes = LinkedBlockingQueue<Vote>()
        val next = createServer(true, dataDirectory, token, port, receivedVotes, socketHandover = handover)
        old.start()
        old.stop(keepSocket = true)

        Socket().use { socket ->
            socket.soTimeout = 5000
            socket.connect(InetSocketAddress("127.0.0.1", port), 2000)
            next.start()
            val challenge = socket.reader().readLine().split(' ').last()
            socket.outputStream.write(encodeV2(challenge, token))
            socket.outputStream.flush()

            assertEquals("ExamplePlayer", receivedVotes.poll(5, TimeUnit.SECONDS)?.username)
        }
        next.stop()
        assertThrows<ConnectException> { Socket("127.0.0.1", port).close() }
        Unit
    }

    @Test
    fun `the next engine uses a new port if the configuration changed`() = runBlocking {
        val oldPort = availablePort()
        val dataDirectory = temporaryDirectory.resolve("handover-port")
        val handover = FakeSocketHandover()
        val old = createServer(true, dataDirectory, port = oldPort, socketHandover = handover)
        val next = createServer(true, dataDirectory, socketHandover = handover)
        old.start()
        old.stop(keepSocket = true)

        next.start()
        try {
            connect(next).use { assertTrue(it.reader().readLine().startsWith("VOTIFIER 2 ")) }
            assertThrows<ConnectException> { Socket("127.0.0.1", oldPort).close() }
        } finally {
            next.stop()
        }
        Unit
    }

    private fun createServer(
        enabled: Boolean,
        dataDirectory: Path,
        token: String? = "shared-vote-token",
        port: Int = availablePort(),
        receivedVotes: LinkedBlockingQueue<Vote> = LinkedBlockingQueue(),
        voteHandler: suspend (Vote) -> Unit = { receivedVotes.offer(it) },
        logger: Logger = Logger.getLogger("VoteServerTest").apply { useParentHandlers = false },
        socketHandover: ServerSocketHandover? = null,
    ) = VoteServer(
        config =
            LocalConfigKeyValues.Votifier(
                enabled = enabled,
                host = "127.0.0.1",
                port = port,
                token = token,
            ),
        keyStore = VotifierKeyStore(dataDirectory.resolve("votifier")),
        voteHandler = voteHandler,
        logger = logger,
        socketHandover = socketHandover,
    )

    private fun connect(server: VoteServer): Socket = Socket().apply {
        soTimeout = 2000
        connect(InetSocketAddress("127.0.0.1", requireNotNull(server.boundPort)), 2000)
    }

    private fun Socket.reader(): BufferedReader = BufferedReader(InputStreamReader(getInputStream(), StandardCharsets.UTF_8))

    private fun availablePort(): Int = ServerSocket(0).use { it.localPort }

    private fun encryptV1(
        keyPair: KeyPair,
        message: String,
    ): ByteArray {
        val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
        cipher.init(Cipher.ENCRYPT_MODE, keyPair.public)
        return cipher.doFinal(message.toByteArray(StandardCharsets.US_ASCII))
    }

    private fun encodeV2(
        challenge: String,
        token: String,
        payloadChallenge: String = challenge,
    ): ByteArray {
        val payload =
            JsonObject()
                .apply {
                    addProperty("serviceName", "ExampleVoteSite")
                    addProperty("username", "ExamplePlayer")
                    addProperty("address", "203.0.113.10")
                    addProperty("timestamp", "1735689600")
                    addProperty("challenge", payloadChallenge)
                }.toString()
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(token.toByteArray(StandardCharsets.UTF_8), "HmacSHA256"))
        val signature = Base64.getEncoder().encodeToString(mac.doFinal(payload.toByteArray(StandardCharsets.UTF_8)))
        val message =
            JsonObject()
                .apply {
                    addProperty("payload", payload)
                    addProperty("signature", signature)
                }.toString()
                .toByteArray(StandardCharsets.UTF_8)
        return ByteBuffer
            .allocate(4 + message.size)
            .putShort(VotifierProtocol.V2_MAGIC.toShort())
            .putShort(message.size.toShort())
            .put(message)
            .array()
    }
}
