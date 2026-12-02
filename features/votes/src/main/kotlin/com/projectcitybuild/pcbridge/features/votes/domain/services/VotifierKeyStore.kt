package com.projectcitybuild.pcbridge.features.votes.domain.services

import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermission
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPrivateKey
import java.security.interfaces.RSAPublicKey
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

class VotifierKeyStore(
    private val directory: Path,
) {
    val publicKeyFile: Path
        get() = directory.resolve("public.key")

    private val privateKeyFile: Path
        get() = directory.resolve("private.key")

    fun loadOrGenerate(): KeyPair {
        Files.createDirectories(directory)

        val publicExists = Files.exists(publicKeyFile)
        val privateExists = Files.exists(privateKeyFile)
        check(publicExists == privateExists) {
            "Votifier keypair is incomplete. Provide both public.key and private.key"
        }

        val keyPair = if (publicExists) {
            load()
        } else {
            generateAndSave()
        }
        validate(keyPair)
        setPrivatePermissions(privateKeyFile)
        return keyPair
    }

    private fun load(): KeyPair {
        val keyFactory = KeyFactory.getInstance("RSA")
        val publicKey = keyFactory.generatePublic(
            X509EncodedKeySpec(readKey(publicKeyFile)),
        )
        val privateKey = keyFactory.generatePrivate(
            PKCS8EncodedKeySpec(readKey(privateKeyFile)),
        )
        return KeyPair(publicKey, privateKey)
    }

    private fun generateAndSave(): KeyPair {
        val keyPair = KeyPairGenerator
            .getInstance("RSA")
            .apply {
                initialize(2048)
            }.generateKeyPair()

        writeKey(publicKeyFile, keyPair.public.encoded, isPrivate = false)
        writeKey(privateKeyFile, keyPair.private.encoded, isPrivate = true)
        return keyPair
    }

    private fun readKey(path: Path): ByteArray {
        val encoded = Files
            .readString(path)
            .lineSequence()
            .filterNot { it.trim().startsWith("-----") }
            .joinToString("")
            .filterNot(Char::isWhitespace)

        return Base64.getDecoder().decode(encoded)
    }

    private fun writeKey(
        path: Path,
        key: ByteArray,
        isPrivate: Boolean,
    ) {
        val temporary = Files.createTempFile(directory, "votifier-key-", ".tmp")
        try {
            if (isPrivate) setPrivatePermissions(temporary)
            Files.writeString(temporary, Base64.getEncoder().encodeToString(key))
            try {
                Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temporary, path)
            }
        } finally {
            Files.deleteIfExists(temporary)
        }
    }

    private fun setPrivatePermissions(path: Path) {
        try {
            Files.setPosixFilePermissions(
                path,
                setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE),
            )
        } catch (_: UnsupportedOperationException) {
            // The data directory still uses the OS's default access controls.
        }
    }

    private fun validate(keyPair: KeyPair) {
        val publicKey = keyPair.public as? RSAPublicKey
            ?: error("Votifier public key is not RSA")
        val privateKey = keyPair.private as? RSAPrivateKey
            ?: error("Votifier private key is not RSA")
        check(publicKey.modulus.bitLength() == 2048 && privateKey.modulus.bitLength() == 2048) {
            "Votifier keypair must use 2048-bit RSA"
        }
        check(publicKey.modulus == privateKey.modulus) {
            "Votifier public and private keys do not match"
        }
    }
}
