package com.projectcitybuild.pcbridge.features.votes.domain.services

import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.reflect.TypeToken
import com.projectcitybuild.pcbridge.core.filestorage.JsonFileStorage
import com.projectcitybuild.pcbridge.features.votes.domain.data.PendingVoteRecord
import com.projectcitybuild.pcbridge.features.votes.domain.data.PendingVoteStatus
import com.projectcitybuild.pcbridge.features.votes.domain.data.Vote
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermission
import java.util.UUID

internal class PendingVoteStore(
    private val file: Path,
    private val nowMillis: () -> Long = System::currentTimeMillis,
) {
    private val lock = Any()
    private val namespaceId by lazy(::loadOrCreateNamespaceId)
    private val storage = JsonFileStorage<List<PendingVoteRecord>>(
        object : TypeToken<List<PendingVoteRecord>>() {},
    )
    private var records = load()

    fun enqueue(vote: Vote): PendingVoteRecord = synchronized(lock) {
        val eventId = eventIdFor(vote)
        records[eventId] ?: PendingVoteRecord(eventId = eventId, vote = vote).also {
            updateRecords(records + (eventId to it))
        }
    }

    fun eventIdFor(vote: Vote): String {
        val canonicalVote = Gson().toJson(
            JsonArray().apply {
                add(namespaceId)
                add(vote.serviceName)
                add(vote.username)
                add(vote.address)
                add(vote.timestamp)
                add(vote.additionalData)
            },
        )
        return UUID.nameUUIDFromBytes(canonicalVote.toByteArray(Charsets.UTF_8)).toString()
    }

    fun get(eventId: String): PendingVoteRecord? = synchronized(lock) {
        records[eventId]
    }

    fun all(): List<PendingVoteRecord> = synchronized(lock) {
        records.values.toList()
    }

    fun due(nowMillis: Long): List<PendingVoteRecord> = synchronized(lock) {
        records.values.filter {
            it.status == PendingVoteStatus.PENDING && it.nextAttemptAtMillis <= nowMillis
        }
    }

    fun recordRetry(
        eventId: String,
        nowMillis: Long,
        failure: String,
    ) = synchronized(lock) {
        val current = records[eventId] ?: return@synchronized
        val attempts = current.attempts + 1
        val delayMillis = RETRY_BASE_MILLIS * (1L shl (attempts - 1).coerceAtMost(MAX_BACKOFF_SHIFT))
        update(eventId) {
            it.copy(
                attempts = attempts,
                nextAttemptAtMillis = nowMillis + delayMillis.coerceAtMost(MAX_RETRY_DELAY_MILLIS),
                failure = failure,
            )
        }
    }

    fun markFailed(
        eventId: String,
        failure: String,
    ) = synchronized(lock) {
        update(eventId) {
            it.copy(status = PendingVoteStatus.FAILED, failure = failure)
        }
    }

    fun remove(eventId: String) = synchronized(lock) {
        if (eventId in records) updateRecords(records - eventId)
    }

    fun pendingCount(): Int = synchronized(lock) {
        records.values.count { it.status == PendingVoteStatus.PENDING }
    }

    fun currentTimeMillis(): Long = nowMillis()

    fun failedCount(): Int = synchronized(lock) {
        records.values.count { it.status == PendingVoteStatus.FAILED }
    }

    private fun update(
        eventId: String,
        transform: (PendingVoteRecord) -> PendingVoteRecord,
    ) {
        val current = records[eventId] ?: return
        updateRecords(records + (eventId to transform(current)))
    }

    private fun updateRecords(updated: Map<String, PendingVoteRecord>) {
        persist(updated.values)
        records = updated
    }

    private fun load(): Map<String, PendingVoteRecord> {
        if (!Files.exists(file)) return emptyMap()

        val loaded = try {
            storage.readSync(file.toFile())
        } catch (failure: Exception) {
            throw IllegalStateException("Could not read the pending Votifier vote queue", failure)
        } ?: throw IllegalStateException("The pending Votifier vote queue is empty or invalid")

        val recordsById = loaded.associateBy(PendingVoteRecord::eventId)
        check(recordsById.size == loaded.size) { "The pending Votifier vote queue has duplicate event IDs" }
        check(
            loaded.all { it.eventId.isNotBlank() && it.attempts >= 0 },
        ) {
            "The pending Votifier vote queue contains an invalid record"
        }
        return recordsById
    }

    private fun persist(records: Collection<PendingVoteRecord>) {
        Files.createDirectories(file.parent)
        val temporary = Files.createTempFile(file.parent, "pending-votes-", ".tmp")
        try {
            setPrivatePermissions(temporary)
            storage.writeSync(temporary.toFile(), records.toList())
            setPrivatePermissions(temporary)
            moveIntoPlace(temporary, file)
        } finally {
            Files.deleteIfExists(temporary)
        }
    }

    private fun loadOrCreateNamespaceId(): String {
        val namespaceFile = file.resolveSibling("pending-votes-instance-id")
        if (Files.exists(namespaceFile)) {
            return try {
                UUID.fromString(Files.readString(namespaceFile).trim()).toString()
            } catch (failure: Exception) {
                throw IllegalStateException("The pending Votifier vote namespace is invalid", failure)
            }
        }

        val namespace = UUID.randomUUID().toString()
        atomicWrite(namespaceFile, namespace, "pending-vote-namespace-")
        return namespace
    }

    private fun atomicWrite(
        destination: Path,
        content: String,
        temporaryPrefix: String,
    ) {
        Files.createDirectories(destination.parent)
        val temporary = Files.createTempFile(destination.parent, temporaryPrefix, ".tmp")
        try {
            setPrivatePermissions(temporary)
            Files.writeString(temporary, content)
            moveIntoPlace(temporary, destination)
            setPrivatePermissions(destination)
        } finally {
            Files.deleteIfExists(temporary)
        }
    }

    private fun moveIntoPlace(
        temporary: Path,
        destination: Path,
    ) {
        try {
            Files.move(
                temporary,
                destination,
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING)
        }
        setPrivatePermissions(destination)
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

    private companion object {
        const val RETRY_BASE_MILLIS = 5_000L
        const val MAX_RETRY_DELAY_MILLIS = 60 * 60 * 1_000L
        const val MAX_BACKOFF_SHIFT = 20
    }
}
