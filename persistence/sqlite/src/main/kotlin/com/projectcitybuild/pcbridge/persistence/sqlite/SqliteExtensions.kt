package com.projectcitybuild.pcbridge.persistence.sqlite

import com.projectcitybuild.pcbridge.core.outbox.contracts.PersistenceFailure
import com.projectcitybuild.pcbridge.core.persistence.sqlite.SqlitePersistenceStore
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.sql.SQLException
import java.sql.Types

internal const val MAX_ERROR_LENGTH = 2_000

/**
 * Runs [block] with exclusive access to the connection, and changes SQL errors
 * to [PersistenceFailure].
 */
internal suspend fun <T> SqlitePersistenceStore.withPersistence(block: () -> T): T = withConnection {
    try {
        block()
    } catch (failure: SQLException) {
        throw PersistenceFailure("SQLite persistence operation failed", failure)
    }
}

internal fun ResultSet.getNullableLong(column: String): Long? = getLong(column).let { if (wasNull()) null else it }

internal fun PreparedStatement.setNullableLong(
    index: Int,
    value: Long?,
) {
    if (value == null) setNull(index, Types.BIGINT) else setLong(index, value)
}
