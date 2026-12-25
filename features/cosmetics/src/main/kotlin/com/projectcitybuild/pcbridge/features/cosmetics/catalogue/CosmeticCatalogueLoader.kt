package com.projectcitybuild.pcbridge.features.cosmetics.catalogue

import com.projectcitybuild.pcbridge.core.filestorage.FileStorage
import com.projectcitybuild.pcbridge.core.observability.logging.log
import com.projectcitybuild.pcbridge.platform.paper.scheduling.SpigotTimer
import com.projectcitybuild.pcbridge.runtime.lifecycle.BackgroundService
import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownReason
import com.projectcitybuild.pcbridge.runtime.lifecycle.StartReason
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import kotlin.time.Duration.Companion.minutes

/**
 * Gets the cosmetics from PCB. Keeps a copy in a file, thus players keep their
 * effects when PCB is not available.
 */
class CosmeticCatalogueLoader(
    private val catalogue: CosmeticCatalogue,
    private val fetch: suspend () -> List<CosmeticDefinition>,
    private val file: File,
    private val fileStorage: FileStorage<List<CosmeticDefinition>>,
    private val timer: SpigotTimer,
) : BackgroundService {
    // Before the ticker, thus the effects continue after a hot reload.
    override val priority = 550

    private val mutex = Mutex()

    /** False if the last request to PCB failed. */
    @Volatile
    private var isUpToDate = false

    override suspend fun start(reason: StartReason) {
        runSafely("read the saved cosmetics") { fileStorage.read(file)?.let { catalogue.update(it) } }
        var minutes = 0
        timer.scheduleRepeating(TIMER_ID, repeatingInterval = 1.minutes) {
            // PCB sends an event for each change, but an event can be lost.
            if (!isUpToDate || minutes % REFRESH_MINUTES == 0) refresh()
            minutes++
        }
    }

    // The engine stops the timer.
    override suspend fun stop(reason: ShutdownReason) = Unit

    /**
     * Keeps the current cosmetics if PCB is not available.
     *
     * One request at a time. If not, an older response could replace a newer one.
     */
    suspend fun refresh() = mutex.withLock {
        runSafely("get the cosmetics from PCB") {
            isUpToDate = false
            val definitions = fetch()
            isUpToDate = true
            if (catalogue.update(definitions)) {
                runSafely("save the cosmetics") { fileStorage.write(file, definitions) }
            }
        }
    }

    private suspend fun runSafely(
        subject: String,
        work: suspend () -> Unit,
    ) {
        try {
            work()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.warn { "Could not $subject: ${e.message}" }
        }
    }

    private companion object {
        const val TIMER_ID = "cosmetics_refresh"
        const val REFRESH_MINUTES = 15
    }
}
