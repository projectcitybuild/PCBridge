package com.projectcitybuild.pcbridge.features.votes

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.projectcitybuild.pcbridge.core.localconfig.LocalConfigKeyValues
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.security.KeyPair
import java.util.Base64
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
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
                assertTrue(greeting.startsWith("VOTIFIER 2 "))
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
    fun `official v2 framed vote authenticates and receives success response`() = runBlocking {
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
        val (server, receivedVotes) = createStartedServer(temporaryDirectory.resolve("invalid-v2"), token)
        try {
            connect(server).use { socket ->
                val challenge = socket.reader().readLine().split(' ').last()
                socket.outputStream.write(encodeV2(challenge, "incorrect-token"))
                socket.outputStream.flush()

                val response = JsonParser.parseString(socket.reader().readLine()).asJsonObject
                assertEquals("error", response.get("status").asString)
            }
            assertNull(receivedVotes.poll(100, TimeUnit.MILLISECONDS))

            connect(server).use { socket ->
                val challenge = socket.reader().readLine().split(' ').last()
                socket.outputStream.write(encodeV2(challenge, token))
                socket.outputStream.flush()
                assertEquals("ok", JsonParser.parseString(socket.reader().readLine()).asJsonObject.get("status").asString)
            }
            assertEquals("ExamplePlayer", receivedVotes.poll(2, TimeUnit.SECONDS)?.username)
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
    ): Pair<VoteServer, LinkedBlockingQueue<Vote>> {
        val port = availablePort()
        val receivedVotes = LinkedBlockingQueue<Vote>()
        val server = createServer(
            enabled = true,
            dataDirectory = dataDirectory,
            token = token,
            port = port,
            receivedVotes = receivedVotes,
        )
        server.start()
        assertEquals(port, server.boundPort)
        return server to receivedVotes
    }

    private fun createServer(
        enabled: Boolean,
        dataDirectory: Path,
        token: String? = "shared-vote-token",
        port: Int = availablePort(),
        receivedVotes: LinkedBlockingQueue<Vote> = LinkedBlockingQueue(),
    ) = VoteServer(
        config =
            LocalConfigKeyValues.Votifier(
                enabled = enabled,
                host = "127.0.0.1",
                port = port,
                token = token,
            ),
        keyStore = VotifierKeyStore(dataDirectory.resolve("votifier")),
        voteHandler = { receivedVotes.offer(it) },
        logger = Logger.getLogger("VoteServerTest").apply { useParentHandlers = false },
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
    ): ByteArray {
        val payload =
            JsonObject().apply {
                addProperty("serviceName", "ExampleVoteSite")
                addProperty("username", "ExamplePlayer")
                addProperty("address", "203.0.113.10")
                addProperty("timestamp", "1735689600")
                addProperty("challenge", challenge)
            }.toString()
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(token.toByteArray(StandardCharsets.UTF_8), "HmacSHA256"))
        val signature = Base64.getEncoder().encodeToString(mac.doFinal(payload.toByteArray(StandardCharsets.UTF_8)))
        val message =
            JsonObject().apply {
                addProperty("payload", payload)
                addProperty("signature", signature)
            }.toString().toByteArray(StandardCharsets.UTF_8)
        return ByteBuffer.allocate(4 + message.size)
            .putShort(VotifierProtocol.V2_MAGIC.toShort())
            .putShort(message.size.toShort())
            .put(message)
            .array()
    }
}
