package com.projectcitybuild.pcbridge.features.votes

import com.projectcitybuild.pcbridge.features.votes.domain.services.VotifierKeyStore
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermission
import java.security.interfaces.RSAPrivateKey
import java.security.interfaces.RSAPublicKey

class VotifierKeyStoreTest {
    @TempDir
    lateinit var temporaryDirectory: Path

    @Test
    fun `generates and reuses NuVotifier compatible 2048 bit key files`() {
        val store = VotifierKeyStore(temporaryDirectory.resolve("votifier"))

        val generated = store.loadOrGenerate()
        val loaded = store.loadOrGenerate()

        assertEquals(2048, (generated.public as RSAPublicKey).modulus.bitLength())
        assertEquals(2048, (generated.private as RSAPrivateKey).modulus.bitLength())
        assertArrayEquals(generated.public.encoded, loaded.public.encoded)
        assertArrayEquals(generated.private.encoded, loaded.private.encoded)
        assertTrue(Files.size(store.publicKeyFile) > 0)
        assertTrue(Files.size(store.publicKeyFile.parent.resolve("private.key")) > 0)
    }

    @Test
    fun `loads existing NuVotifier base64 key files`() {
        val source = VotifierKeyStore(temporaryDirectory.resolve("source"))
        val keyPair = source.loadOrGenerate()
        val importedDirectory = temporaryDirectory.resolve("imported")
        Files.createDirectories(importedDirectory)
        Files.copy(source.publicKeyFile, importedDirectory.resolve("public.key"))
        Files.copy(source.publicKeyFile.parent.resolve("private.key"), importedDirectory.resolve("private.key"))

        val imported = VotifierKeyStore(importedDirectory).loadOrGenerate()

        assertArrayEquals(keyPair.public.encoded, imported.public.encoded)
        assertArrayEquals(keyPair.private.encoded, imported.private.encoded)
    }

    @Test
    fun `rejects an incomplete keypair without generating the missing key`() {
        val directory = temporaryDirectory.resolve("incomplete")
        Files.createDirectories(directory)
        Files.writeString(directory.resolve("public.key"), "existing public key")
        val store = VotifierKeyStore(directory)

        assertThrows(IllegalStateException::class.java) {
            store.loadOrGenerate()
        }
        assertFalse(Files.exists(directory.resolve("private.key")))
    }

    @Test
    fun `rejects a public and private key that do not match`() {
        val publicStore = VotifierKeyStore(temporaryDirectory.resolve("public-source"))
        val privateStore = VotifierKeyStore(temporaryDirectory.resolve("private-source"))
        publicStore.loadOrGenerate()
        privateStore.loadOrGenerate()

        val importedDirectory = temporaryDirectory.resolve("mismatched")
        Files.createDirectories(importedDirectory)
        Files.copy(publicStore.publicKeyFile, importedDirectory.resolve("public.key"))
        Files.copy(
            privateStore.publicKeyFile.parent.resolve("private.key"),
            importedDirectory.resolve("private.key"),
        )

        assertThrows(IllegalStateException::class.java) {
            VotifierKeyStore(importedDirectory).loadOrGenerate()
        }
    }

    @Test
    fun `restricts private key permissions on POSIX file systems`() {
        assumeTrue(Files.getFileStore(temporaryDirectory).supportsFileAttributeView("posix"))
        val store = VotifierKeyStore(temporaryDirectory.resolve("permissions"))

        store.loadOrGenerate()

        assertEquals(
            setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE),
            Files.getPosixFilePermissions(store.publicKeyFile.parent.resolve("private.key")),
        )
    }
}
