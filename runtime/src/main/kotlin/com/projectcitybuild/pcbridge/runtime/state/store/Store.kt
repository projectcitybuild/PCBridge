package com.projectcitybuild.pcbridge.runtime.state.store

import com.google.gson.Gson
import com.google.gson.JsonElement
import com.projectcitybuild.pcbridge.core.observability.logging.log
import com.projectcitybuild.pcbridge.core.observability.logging.logSync
import com.projectcitybuild.pcbridge.core.observability.tracing.TracerFactory
import com.projectcitybuild.pcbridge.core.filestorage.FileStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Persists arbitrary, feature-owned state to storage.
 *
 * Each feature keeps its own state completely separate from other features by
 * reading/mutating it through its own [FeatureStateKey] (see [featureStateKey]).
 * Internally, every feature's state is kept in its own slot, keyed by name, so
 * a feature can neither see nor accidentally clobber another feature's state,
 * and new features can start persisting state without any changes to [Store].
 *
 * [mutate] changes the state in memory only. [StoreAutosave] saves the changes
 * at an interval, thus a crash can lose the changes of the last interval. If a
 * change must not be lost, call [persist] after [mutate].
 */
class Store(
    private val file: File,
    private val fileStorage: FileStorage<Map<String, JsonElement>>,
) {
    private val tracer = TracerFactory.make("store")
    private val mutex = Mutex()
    private val gson = Gson()

    @Volatile
    private var slots: Map<String, JsonElement> = emptyMap()
    private var hydrated = false
    private var closed = false

    /** The slots that the file contains. Each mutation makes a new map. */
    private var savedSlots: Map<String, JsonElement> = slots

    /**
     * Restores the state from storage
     */
    suspend fun hydrate() = tracer.trace("hydrate") {
        log.info { "Hydrating Store state from storage" }

        mutex.withLock {
            val deserialized = fileStorage.read(file)
            slots = deserialized ?: emptyMap()
            savedSlots = slots
            hydrated = true
            if (deserialized == null) {
                log.info { "No persisted data found" }
            }
        }
    }

    /**
     * Saves the state to storage
     */
    suspend fun persist() = tracer.trace("persist") {
        logSync.info { "Persisting Store state to storage" }

        mutex.withLock { save() }
    }

    /**
     * Saves the state to storage if it changed after the last save
     */
    suspend fun persistIfChanged() {
        mutex.withLock {
            if (slots !== savedSlots) save()
        }
    }

    /**
     * Prevents all subsequent saves. In a hot reload, the next engine uses the
     * same file, thus this engine must not write to it again.
     */
    suspend fun close() {
        // The lock waits for a save that is in progress.
        mutex.withLock { closed = true }
    }

    private suspend fun save() {
        check(hydrated) { "Cannot persist Store before successful hydration" }
        check(!closed) { "Cannot persist Store after it is closed" }

        val current = slots
        fileStorage.write(file, current)
        savedSlots = current
    }

    /**
     * Reads a feature's own slice of state, or its declared default if it
     * hasn't been stored yet.
     */
    fun <T : Any> state(key: FeatureStateKey<T>): T {
        val slot = slots[key.name] ?: return key.default
        return gson.fromJson(slot, key.type)
    }

    /**
     * Mutates a feature's own slice of state in isolation, without affecting
     * any other feature's state, and returns the new value.
     */
    suspend fun <T : Any> mutate(
        key: FeatureStateKey<T>,
        mutation: (T) -> T,
    ): T = withContext(Dispatchers.IO) {
        tracer.trace("mutate") {
            mutex.withLock {
                val prev = state(key)
                val next = mutation(prev)

                slots = slots + (key.name to gson.toJsonTree(next))

                log.debug(
                    "Feature state mutated",
                    mapOf(
                        "key" to key.name,
                        "prev" to prev,
                        "next" to next,
                    ),
                )

                next
            }
        }
    }
}
