package com.projectcitybuild.pcbridge.features.votes.domain.services

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.projectcitybuild.pcbridge.features.votes.domain.data.Vote
import java.io.DataInputStream
import java.math.BigInteger
import java.net.Inet6Address
import java.net.InetAddress
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

internal object VotifierProtocol {
    const val V2_MAGIC = 0x733A
    const val V1_PAYLOAD_SIZE = 256
    const val V2_MAX_FRAME_SIZE = 1024

    private const val V2_HEADER_SIZE = 4
    private const val V2_MAX_PAYLOAD_SIZE = V2_MAX_FRAME_SIZE - V2_HEADER_SIZE
    private const val MAX_TIMESTAMP_MILLIS = 253402300799999L
    private const val SECONDS_TO_MILLIS_THRESHOLD = 100_000_000_000L
    private const val PLACEHOLDER_TOKEN = "REPLACE_WITH_A_RANDOM_SECRET"
    private val random = SecureRandom()

    fun newChallenge(): String = BigInteger(130, random).toString(32)

    // NuVotifier sends this greeting for both protocols; the incoming packet selects v1 or v2.
    fun greeting(challenge: String): ByteArray = "VOTIFIER 2 $challenge\n".toByteArray(StandardCharsets.UTF_8)

    fun readVote(
        input: DataInputStream,
        privateKey: PrivateKey,
        challenge: String,
        token: String?,
        onProtocolDetected: (isV2: Boolean) -> Unit,
    ): Vote {
        val magic = input.readUnsignedShort()
        if (magic == V2_MAGIC) {
            onProtocolDetected(true)

            val payloadLength = input.readUnsignedShort()
            require(payloadLength in 1..V2_MAX_PAYLOAD_SIZE) { "Invalid Votifier v2 frame length" }

            val payload = ByteArray(payloadLength)
            input.readFully(payload)

            return parseV2(
                payloadJson = payload.toString(StandardCharsets.UTF_8),
                challenge = challenge,
                token = token,
            )
        }

        onProtocolDetected(false)

        val encryptedPayload = byteArrayOf(
            (magic ushr 8).toByte(),
            magic.toByte(),
        ) + ByteArray(V1_PAYLOAD_SIZE - 2).also(input::readFully)

        return parseV1(encryptedPayload, privateKey)
    }

    fun parseV1(
        encryptedPayload: ByteArray,
        privateKey: PrivateKey,
    ): Vote {
        require(encryptedPayload.size == V1_PAYLOAD_SIZE) { "Invalid Votifier v1 payload length" }

        val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
        cipher.init(Cipher.DECRYPT_MODE, privateKey)

        val plaintext = cipher.doFinal(encryptedPayload)
        val message = StandardCharsets.US_ASCII
            .newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(plaintext))
            .toString()

        require('\u0000' !in message) { "Malformed Votifier v1 payload (${describeLayout(message)})" }

        val lines = message.split('\n').map { it.removeSuffix("\r") }.toMutableList()
        if (lines.lastOrNull().isNullOrEmpty()) lines.removeAt(lines.lastIndex)

        require(lines.size == 5 && lines[0] == "VOTE") { "Malformed Votifier v1 vote" }

        return createVote(
            serviceName = lines[1],
            username = lines[2],
            address = lines[3],
            timestamp = lines[4],
        )
    }

    // Temporary diagnostics. The result must not contain text from the vote,
    // because the text identifies the voter.
    private fun describeLayout(message: String): String {
        fun positions(char: Char) = message.indices.filter { message[it] == char }

        return "length=${message.length}, NUL at ${positions('\u0000')}, newline at ${positions('\n')}"
    }

    fun parseV2(
        payloadJson: String,
        challenge: String,
        token: String?,
    ): Vote {
        val message = JsonParser.parseString(payloadJson).requireObject("Votifier v2 message")
        val payload = message.requiredString("payload")
        val signature = Base64.getDecoder().decode(message.requiredString("signature"))
        val votePayload = JsonParser.parseString(payload).requireObject("Votifier v2 payload")

        require(votePayload.requiredString("challenge") == challenge) { "Invalid Votifier v2 challenge" }

        val configuredToken = token?.takeIf { it.isNotBlank() && it != PLACEHOLDER_TOKEN }
            ?: throw IllegalArgumentException("Votifier v2 shared token is not configured")

        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(configuredToken.toByteArray(StandardCharsets.UTF_8), "HmacSHA256"))

        val expectedSignature = mac.doFinal(payload.toByteArray(StandardCharsets.UTF_8))
        require(signature.size == expectedSignature.size && MessageDigest.isEqual(signature, expectedSignature)) {
            "Invalid Votifier v2 signature"
        }

        val additionalData = votePayload
            .get("additionalData")
            ?.takeUnless(JsonElement::isJsonNull)
            ?.let { it.asString.also { value -> Base64.getDecoder().decode(value) } }

        return createVote(
            serviceName = votePayload.requiredString("serviceName"),
            username = votePayload.requiredString("username"),
            address = votePayload.requiredString("address"),
            timestamp = votePayload.requiredScalarString("timestamp"),
            additionalData = additionalData,
        )
    }

    private fun createVote(
        serviceName: String,
        username: String,
        address: String,
        timestamp: String,
        additionalData: String? = null,
    ): Vote {
        require(serviceName.isNotBlank() && serviceName.length <= 191) { "Invalid vote service name" }
        require(username.matches(Regex("[A-Za-z0-9_]{3,16}"))) { "Invalid Minecraft username" }
        require(isIpAddress(address)) { "Invalid vote address" }
        require(additionalData == null || additionalData.length <= 65535) { "Vote additional data is too long" }

        return Vote(
            serviceName = serviceName,
            username = username,
            address = address,
            timestamp = parseTimestamp(timestamp),
            additionalData = additionalData,
        )
    }

    private fun parseTimestamp(timestamp: String): Long {
        val value = timestamp.toLongOrNull()
            ?: throw IllegalArgumentException("Invalid vote timestamp")

        require(value >= 0) { "Invalid vote timestamp" }

        val milliseconds = if (value < SECONDS_TO_MILLIS_THRESHOLD) {
            Math.multiplyExact(value, 1000)
        } else {
            value
        }
        require(milliseconds <= MAX_TIMESTAMP_MILLIS) { "Invalid vote timestamp" }

        return milliseconds
    }

    private fun isIpAddress(address: String): Boolean {
        if (address.isBlank() || '%' in address) return false
        if (':' in address) {
            return try {
                InetAddress.getByName(address) is Inet6Address || address.startsWith("::ffff:")
            } catch (_: Exception) {
                false
            }
        }

        val parts = address.split('.')
        return parts.size == 4 && parts.all { part ->
            part.isNotEmpty() &&
                part.all(Char::isDigit) &&
                part.toIntOrNull()?.let { it in 0..255 } == true
        }
    }

    private fun JsonElement.requireObject(description: String): JsonObject {
        require(isJsonObject) { "Invalid $description" }
        return asJsonObject
    }

    private fun JsonObject.requiredString(field: String): String {
        val value = get(field)
        require(value != null && value.isJsonPrimitive && value.asJsonPrimitive.isString) {
            "Missing or invalid Votifier v2 field"
        }
        return value.asString
    }

    private fun JsonObject.requiredScalarString(field: String): String {
        val value = get(field)
        require(value != null && value.isJsonPrimitive && !value.isJsonNull) {
            "Missing or invalid Votifier v2 field"
        }
        return value.asString
    }
}
