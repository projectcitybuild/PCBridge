package com.projectcitybuild.pcbridge.persistence.sqlite

import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxStore
import com.projectcitybuild.pcbridge.core.persistence.sqlite.SqlitePersistenceStore
import com.projectcitybuild.pcbridge.features.bans.domain.LocalBanStore

/**
 * All stores of one database, as the engine makes them.
 */
class SqliteStores(
    private val database: SqlitePersistenceStore,
) : OutboxStore by SqliteOutboxStore(database),
    LocalBanStore by SqliteLocalBanStore(database) {
    suspend fun open() = SqliteDatabaseSchema(database).open()
}
