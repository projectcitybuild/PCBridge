package com.projectcitybuild.pcbridge.core.persistence.sqlite

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.nio.file.Files
import java.nio.file.Path
import java.sql.Connection
import java.sql.DriverManager

class SqlitePersistenceStore(
    databasePath: Path,
) : Closeable {
    private val lock = Mutex()
    val connection: Connection

    init {
        Files.createDirectories(databasePath.toAbsolutePath().parent)
        connection = DriverManager.getConnection("jdbc:sqlite:${databasePath.toAbsolutePath()}")
        connection.createStatement().use { statement ->
            statement.execute("PRAGMA journal_mode = WAL")
            statement.execute("PRAGMA synchronous = FULL")
            statement.execute("PRAGMA foreign_keys = ON")
            statement.execute("PRAGMA busy_timeout = 5000")
        }
    }

    /**
     * Runs [block] with exclusive access to the connection.
     *
     * The IO dispatcher must get and release the lock. If the thread of the
     * caller releases it, a caller on the server thread keeps the lock when the
     * server stops, because that thread does not continue coroutines then. The
     * shutdown cannot use the database after that.
     */
    suspend fun <T> withConnection(block: () -> T): T = withContext(Dispatchers.IO) {
        lock.withLock {
            block()
        }
    }

    fun <T> transaction(block: () -> T): T {
        val previousAutoCommit = connection.autoCommit
        connection.autoCommit = false
        try {
            return block().also { connection.commit() }
        } catch (failure: Throwable) {
            connection.rollback()
            throw failure
        } finally {
            connection.autoCommit = previousAutoCommit
        }
    }

    override fun close() {
        connection.close()
    }
}
