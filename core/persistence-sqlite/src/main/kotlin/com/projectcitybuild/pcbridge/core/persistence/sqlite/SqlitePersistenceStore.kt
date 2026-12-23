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

/**
 * A connection to a SQLite database.
 *
 * The constructor does not touch the file system. Call [open] before you use
 * the database.
 */
class SqlitePersistenceStore(
    private val databasePath: Path,
) : Closeable {
    private val lock = Mutex()

    @Volatile
    private var openedConnection: Connection? = null

    val connection: Connection
        get() = checkNotNull(openedConnection) { "The database is not open" }

    /**
     * Opens the database, and creates the file if it does not exist.
     */
    suspend fun open() = withConnection {
        check(openedConnection == null) { "The database was already opened" }

        Files.createDirectories(databasePath.toAbsolutePath().parent)
        val candidate = DriverManager.getConnection("jdbc:sqlite:${databasePath.toAbsolutePath()}")
        try {
            candidate.createStatement().use { statement ->
                statement.execute("PRAGMA journal_mode = WAL")
                statement.execute("PRAGMA synchronous = FULL")
                statement.execute("PRAGMA foreign_keys = ON")
                statement.execute("PRAGMA busy_timeout = 5000")
            }
        } catch (failure: Throwable) {
            try {
                candidate.close()
            } catch (closeFailure: Throwable) {
                failure.addSuppressed(closeFailure)
            }
            throw failure
        }
        openedConnection = candidate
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

    /**
     * Closes the database. Does nothing if the database was not opened.
     */
    override fun close() {
        openedConnection?.close()
    }
}
