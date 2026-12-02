package com.projectcitybuild.pcbridge.features.votes

import com.google.gson.JsonObject
import com.projectcitybuild.pcbridge.features.votes.domain.data.Vote
import com.projectcitybuild.pcbridge.features.votes.domain.services.VotifierProtocol
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.KeyPairGenerator
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

class VotifierProtocolTest {
    private val keyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()

    @Test
    fun `parses and decrypts v1 vote with timestamp converted to milliseconds`() {
        val vote =
            VotifierProtocol.parseV1(
                encryptedV1("VOTE\nExampleVoteSite\nExamplePlayer\n203.0.113.10\n1735689600"),
                keyPair.private,
            )

        assertEquals(Vote("ExampleVoteSite", "ExamplePlayer", "203.0.113.10", 1735689600000), vote)
    }

    @Test
    fun `rejects invalid v1 ciphertext header fields addresses and timestamps`() {
        assertThrows(Exception::class.java) {
            VotifierProtocol.parseV1(ByteArray(256), keyPair.private)
        }
        assertThrows(IllegalArgumentException::class.java) {
            VotifierProtocol.parseV1(encryptedV1("NOTVOTE\nExampleVoteSite\nExamplePlayer\n203.0.113.10\n1"), keyPair.private)
        }
        assertThrows(IllegalArgumentException::class.java) {
            VotifierProtocol.parseV1(encryptedV1("VOTE\nExampleVoteSite\n<bad>\n203.0.113.10\n1"), keyPair.private)
        }
        assertThrows(IllegalArgumentException::class.java) {
            VotifierProtocol.parseV1(encryptedV1("VOTE\nExampleVoteSite\nExamplePlayer\nlocalhost\n1"), keyPair.private)
        }
        assertThrows(IllegalArgumentException::class.java) {
            VotifierProtocol.parseV1(encryptedV1("VOTE\nExampleVoteSite\nExamplePlayer\n203.0.113.10\ninvalid"), keyPair.private)
        }
    }

    @Test
    fun `parses official v2 json payload and hmac using the connection challenge`() {
        val challenge = "challenge-from-nuvotifier"
        val token = "shared-vote-token"
        val vote =
            VotifierProtocol.parseV2(
                payloadJson(
                    challenge = challenge,
                    token = token,
                    timestamp = "1735689600123",
                    additionalData = Base64.getEncoder().encodeToString("metadata".toByteArray()),
                ),
                challenge = challenge,
                token = token,
            )

        assertEquals(
            Vote(
                "ExampleVoteSite",
                "ExamplePlayer",
                "203.0.113.10",
                1735689600123,
                Base64.getEncoder().encodeToString("metadata".toByteArray()),
            ),
            vote,
        )
    }

    @Test
    fun `rejects v2 votes with missing token invalid signature or wrong challenge`() {
        val challenge = "right-challenge"
        val token = "shared-vote-token"
        val payload = payloadJson(challenge, token)

        assertThrows(IllegalArgumentException::class.java) {
            VotifierProtocol.parseV2(payload, challenge, null)
        }
        assertThrows(IllegalArgumentException::class.java) {
            VotifierProtocol.parseV2(payload, challenge, "incorrect-token")
        }
        assertThrows(IllegalArgumentException::class.java) {
            VotifierProtocol.parseV2(payload, "incorrect-challenge", token)
        }
        assertThrows(IllegalArgumentException::class.java) {
            VotifierProtocol.parseV2(payloadJson(challenge, token, username = "Bad Player"), challenge, token)
        }
    }

    @Test
    fun `reads v2 packet using magic and bounded length framing`() {
        val challenge = "connection-challenge"
        val token = "shared-vote-token"
        val packet = framed(payloadJson(challenge, token))
        var detectedV2 = false

        val vote =
            VotifierProtocol.readVote(
                input = DataInputStream(ByteArrayInputStream(packet)),
                privateKey = keyPair.private,
                challenge = challenge,
                token = token,
                onProtocolDetected = { detectedV2 = it },
            )

        assertTrue(detectedV2)
        assertEquals("ExamplePlayer", vote.username)
    }

    @Test
    fun `rejects invalid v2 framing before reading a payload`() {
        val packet =
            ByteBuffer
                .allocate(4)
                .putShort(VotifierProtocol.V2_MAGIC.toShort())
                .putShort((VotifierProtocol.V2_MAX_FRAME_SIZE - 3).toShort())
                .array()
        var detectedV2 = false

        assertThrows(IllegalArgumentException::class.java) {
            VotifierProtocol.readVote(
                input = DataInputStream(ByteArrayInputStream(packet)),
                privateKey = keyPair.private,
                challenge = "challenge",
                token = "shared-vote-token",
                onProtocolDetected = { detectedV2 = it },
            )
        }
        assertTrue(detectedV2)
    }

    @Test
    fun `greeting follows the NuVotifier v2 challenge format`() {
        val greeting = VotifierProtocol.greeting("test-challenge").toString(StandardCharsets.UTF_8)

        assertEquals("VOTIFIER 2 test-challenge\n", greeting)
        assertFalse(greeting.contains("PRIVATE KEY"))
    }

    private fun encryptedV1(message: String): ByteArray {
        val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
        cipher.init(Cipher.ENCRYPT_MODE, keyPair.public)
        return cipher.doFinal(message.toByteArray(StandardCharsets.US_ASCII))
    }

    private fun payloadJson(
        challenge: String,
        token: String,
        timestamp: String = "1735689600",
        username: String = "ExamplePlayer",
        additionalData: String? = null,
    ): String {
        val payload =
            JsonObject().apply {
                addProperty("serviceName", "ExampleVoteSite")
                addProperty("username", username)
                addProperty("address", "203.0.113.10")
                addProperty("timestamp", timestamp)
                addProperty("challenge", challenge)
                additionalData?.let { addProperty("additionalData", it) }
            }
        val rawPayload = payload.toString()
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(token.toByteArray(StandardCharsets.UTF_8), "HmacSHA256"))
        val signature = Base64.getEncoder().encodeToString(mac.doFinal(rawPayload.toByteArray(StandardCharsets.UTF_8)))
        return JsonObject()
            .apply {
                addProperty("payload", rawPayload)
                addProperty("signature", signature)
            }.toString()
    }

    private fun framed(payloadJson: String): ByteArray {
        val bytes = payloadJson.toByteArray(StandardCharsets.UTF_8)
        return ByteBuffer
            .allocate(4 + bytes.size)
            .putShort(VotifierProtocol.V2_MAGIC.toShort())
            .putShort(bytes.size.toShort())
            .put(bytes)
            .array()
    }
}
