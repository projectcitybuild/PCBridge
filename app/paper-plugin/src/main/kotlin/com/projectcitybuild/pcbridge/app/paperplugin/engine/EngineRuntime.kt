package com.projectcitybuild.pcbridge.app.paperplugin.engine

import com.projectcitybuild.pcbridge.app.engineapi.EngineHandover
import com.projectcitybuild.pcbridge.app.engineapi.StopReason
import com.projectcitybuild.pcbridge.app.paperplugin.commands.CommandFingerprint
import com.projectcitybuild.pcbridge.app.paperplugin.commands.CommandMirror
import com.projectcitybuild.pcbridge.app.paperplugin.commands.MirroredCommand
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.logging.Level
import java.util.logging.Logger
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * Owns the active engine, and replaces it without a server restart.
 *
 * Call all functions on the server thread.
 */
class EngineRuntime(
    private val provider: EngineProvider,
    private val mirror: CommandMirror,
    private val serverHooks: EngineServerHooks,
    private val logger: Logger,
    private val timeSource: TimeSource = TimeSource.Monotonic,
) {
    private val mutex = Mutex()

    /**
     * The command tree that Paper has. Each engine must have this tree.
     */
    private var baseline: CommandFingerprint? = null

    @Volatile
    private var active: LoadedEngine? = null

    /**
     * An engine that a hot reload started, but did not make active yet.
     */
    @Volatile
    private var starting: LoadedEngine? = null

    /**
     * True after [disable] starts. A hot reload cannot be cancelled during the
     * swap, thus it must read this value before it makes an engine active.
     *
     * When the plugin is disabled, a hot reload continues on a different
     * thread. Thus, this value and the engines are volatile.
     */
    @Volatile
    private var disabled = false

    /**
     * The engine that [disable] stopped while a hot reload started it.
     */
    @Volatile
    private var stoppedByDisable: LoadedEngine? = null

    /**
     * The handover of the last engine, if no engine uses it. The next engine
     * that starts in a hot reload gets it.
     */
    private var orphanedHandover: EngineHandover? = null

    /**
     * Tells if an engine runs. While this value is false, the engine cannot
     * authorize players who connect.
     */
    val isEngineActive: Boolean
        get() = active != null

    /**
     * Loads and starts the newest engine when Paper enables the plugin.
     *
     * @param registerCommands Registers the command copies with Paper. The
     * runtime calls it before the engine starts.
     */
    suspend fun enable(registerCommands: (List<MirroredCommand>) -> Unit) {
        check(mutex.tryLock()) { "The engine runtime is busy" }
        try {
            check(baseline == null) { "The engine runtime is already enabled" }
            provider.cleanUp()

            val engine = provider.loadNewest()
            try {
                val commands = engine.prepared.commands
                baseline = CommandFingerprint.of(commands)
                registerCommands(commands.map(mirror::mirror))
            } catch (failure: Throwable) {
                discard(engine, failure)
                throw failure
            }

            startOrThrow(engine, handover = null)
            activate(engine)
            logger.info("Engine ${engine.label} is active")
        } finally {
            mutex.unlock()
        }
    }

    /**
     * Replaces the active engine with the newest engine JAR.
     */
    suspend fun hotReload(): HotReloadResult {
        if (!mutex.tryLock()) return HotReloadResult.InProgress
        try {
            val expected = checkNotNull(baseline) { "The engine runtime is not enabled" }

            val enginesInMemory = countEnginesInMemory()
            val candidate = try {
                provider.loadNewest()
            } catch (failure: Throwable) {
                if (failure is CancellationException) throw failure
                logger.log(Level.SEVERE, "Could not load the new engine", failure)
                return HotReloadResult.LoadFailed(failure)
            }

            val diff = try {
                expected.diff(CommandFingerprint.of(candidate.prepared.commands))
            } catch (failure: Throwable) {
                discard(candidate, failure)
                throw failure
            }
            if (!diff.isEmpty) {
                discard(candidate, failure = null)
                logger.warning("Engine ${candidate.label} has a different command tree. Restart the server to use it.")
                return HotReloadResult.CommandsChanged(candidate.label, diff)
            }

            if (disabled) {
                discard(candidate, failure = null)
                return HotReloadResult.NoEngineActive(pluginDisabled())
            }

            // Do not stop part of the way through the swap.
            val result = withContext(NonCancellable) { swap(candidate) }
            return if (result is HotReloadResult.Swapped) result.copy(enginesInMemory = enginesInMemory) else result
        } finally {
            mutex.unlock()
        }
    }

    /**
     * Counts the engines of earlier hot reloads that are still in memory. Call
     * this before a swap: the engine that the swap replaces is always in memory
     * for some time.
     */
    private fun countEnginesInMemory(): Int {
        val labels = provider.unloadedEnginesInMemory()
        if (labels.isNotEmpty()) {
            logger.warning(
                "${labels.size} old engine(s) are still in memory: ${labels.joinToString()}. " +
                    "The next garbage collection can remove them. If this number increases with each hot reload, " +
                    "there is a memory leak: restart the server when possible.",
            )
        }
        return labels.size
    }

    /**
     * Stops the active engine when Paper disables the plugin.
     */
    suspend fun disable() {
        disabled = true
        mirror.unbind()

        if (mutex.isLocked) {
            logger.warning("A hot reload is in progress. Stopping the engines that it uses.")
            // The start of an engine possibly does not complete until the
            // engine stops. In all other steps, wait for the hot reload to end.
            if (starting == null) awaitHotReloadEnd()
        }

        val interrupted = starting
        stoppedByDisable = interrupted
        val engines = listOfNotNull(interrupted, active)
        starting = null
        active = null
        orphanedHandover = null

        val failures = mutableListOf<Throwable>()
        engines.forEach { engine ->
            stop(engine, StopReason.SERVER_STOP)?.let(failures::add)
            unload(engine)?.let(failures::add)
            engine.deleteFiles()
        }

        val first = failures.firstOrNull() ?: return
        failures.drop(1).forEach(first::addSuppressed)
        throw first
    }

    private suspend fun awaitHotReloadEnd() {
        withTimeoutOrNull(HOT_RELOAD_END_TIMEOUT) { mutex.withLock { } }
            ?: logger.warning("The hot reload did not end in $HOT_RELOAD_END_TIMEOUT. Continuing without it.")
    }

    private suspend fun swap(candidate: LoadedEngine): HotReloadResult {
        val previous = active
        logger.info("Swapping engine ${previous?.label ?: "(none)"} for ${candidate.label}")

        val interruptionStart = timeSource.markNow()
        mirror.unbind()
        active = null
        try {
            return replace(previous, candidate, interruptionStart)
        } finally {
            // Unload the old engine last. After an engine stops, its cancelled
            // coroutines and its library threads can still load classes.
            previous?.let(::release)
        }
    }

    private suspend fun replace(
        previous: LoadedEngine?,
        candidate: LoadedEngine,
        interruptionStart: TimeMark,
    ): HotReloadResult {
        var stopFailure: Throwable? = null
        val handover = if (previous == null) {
            orphanedHandover ?: EngineHandover.EMPTY
        } else {
            stopFailure = stop(previous, StopReason.SWAP)
            collectHandover(previous, fallback = EngineHandover.EMPTY)
        }
        orphanedHandover = null
        if (disabled) {
            discard(candidate, failure = null)
            return HotReloadResult.NoEngineActive(pluginDisabled())
        }
        serverHooks.reset()

        val startFailure = start(candidate, handover)
        if (disabled) {
            abandon(candidate)
            return HotReloadResult.NoEngineActive(pluginDisabled())
        }
        if (startFailure == null) {
            activate(candidate)
            val interruption = interruptionStart.elapsedNow()
            serverHooks.refreshCommands()
            logger.info("Engine ${candidate.label} is active")
            logger.info("No engine was active for $interruption")
            return HotReloadResult.Swapped(candidate.label, stopFailure, interruption = interruption)
        }

        logger.log(Level.SEVERE, "Engine ${candidate.label} did not start", startFailure)
        try {
            // The players stay connected, thus the failed engine must not end
            // their sessions.
            stop(candidate, StopReason.SWAP)?.let(startFailure::addSuppressed)
            // The failed engine possibly ended some sessions, thus the data from
            // before its start is not correct now.
            val nextHandover = collectHandover(candidate, fallback = handover)
            serverHooks.reset()

            if (previous == null) {
                orphanedHandover = nextHandover
                serverHooks.refreshCommands()
                return HotReloadResult.NoEngineActive(startFailure)
            }
            return rollBack(previous, nextHandover, startFailure)
        } finally {
            release(candidate)
        }
    }

    private suspend fun rollBack(
        previous: LoadedEngine,
        handover: EngineHandover,
        startFailure: Throwable,
    ): HotReloadResult {
        var unusedHandover = handover
        try {
            val restored = provider.reload(previous)
            if (disabled) {
                discard(restored, failure = null)
                throw pluginDisabled()
            }
            val failure = start(restored, handover)
            if (disabled) {
                abandon(restored)
                throw pluginDisabled()
            }
            if (failure != null) {
                stop(restored, StopReason.SWAP)?.let(failure::addSuppressed)
                unusedHandover = collectHandover(restored, fallback = handover)
                serverHooks.reset()
                release(restored)
                throw failure
            }
            activate(restored)
            logger.warning("Engine ${previous.label} is active again")
            return HotReloadResult.RolledBack(previous.label, startFailure)
        } catch (rollbackFailure: Throwable) {
            startFailure.addSuppressed(rollbackFailure)
            orphanedHandover = unusedHandover
            logger.log(Level.SEVERE, "Engine ${previous.label} did not start again. No engine is active.", rollbackFailure)
            return HotReloadResult.NoEngineActive(startFailure)
        } finally {
            if (!disabled) serverHooks.refreshCommands()
        }
    }

    /**
     * Stops [engine] when its start completed after the plugin was disabled,
     * unless [disable] stopped it.
     */
    private suspend fun abandon(engine: LoadedEngine) {
        if (engine === stoppedByDisable) return

        stop(engine, StopReason.SERVER_STOP)
        unload(engine)
        engine.deleteFiles()
    }

    private fun pluginDisabled() = IllegalStateException("The plugin is disabled")

    /**
     * Sends the commands to [engine], and lets players connect.
     *
     * Do this only after the engine started. Before that, the engine did not
     * restore its state, thus a command could read or change incorrect data.
     */
    private fun activate(engine: LoadedEngine) {
        active = engine
        mirror.bind(engine.prepared.commands)
    }

    /**
     * Starts [engine]. The engine is not active yet, see [activate].
     *
     * @return the failure, or null if the engine started.
     */
    private suspend fun start(
        engine: LoadedEngine,
        handover: EngineHandover?,
    ): Throwable? {
        starting = engine
        return try {
            engine.prepared.start(handover)
            null
        } catch (failure: Throwable) {
            failure
        } finally {
            starting = null
        }
    }

    private suspend fun startOrThrow(
        engine: LoadedEngine,
        handover: EngineHandover?,
    ) {
        val failure = start(engine, handover) ?: return
        stop(engine, StopReason.SERVER_STOP)?.let(failure::addSuppressed)
        unload(engine)?.let(failure::addSuppressed)
        engine.deleteFiles()
        throw failure
    }

    /**
     * Stops [engine].
     *
     * @return the failure, or null if the engine stopped.
     */
    private suspend fun stop(
        engine: LoadedEngine,
        reason: StopReason,
    ): Throwable? = try {
        engine.prepared.stop(reason)
        null
    } catch (failure: Throwable) {
        logger.log(Level.SEVERE, "Engine ${engine.label} did not stop cleanly", failure)
        failure
    }

    /**
     * Gets the handover of a stopped engine, or [fallback] if the engine cannot
     * give it. If the next engine gets no sessions, it authorizes the online
     * players again.
     */
    private fun collectHandover(
        engine: LoadedEngine,
        fallback: EngineHandover,
    ): EngineHandover = try {
        engine.prepared.handover()
    } catch (failure: Throwable) {
        logger.log(Level.SEVERE, "Engine ${engine.label} did not give a handover", failure)
        fallback
    }

    /**
     * Closes the class loader of [engine].
     *
     * @return the failure, or null if the class loader closed.
     */
    private fun unload(engine: LoadedEngine): Throwable? = try {
        engine.closeClassLoader()
        null
    } catch (failure: Throwable) {
        failure
    }

    /**
     * Unloads a stopped engine in a hot reload, and deletes its files.
     */
    private fun release(engine: LoadedEngine) {
        try {
            engine.closeClassLoader()
            engine.deleteFiles()
        } catch (failure: Throwable) {
            logger.log(Level.WARNING, "Could not unload engine ${engine.label}", failure)
        }
    }

    private fun discard(
        engine: LoadedEngine,
        failure: Throwable?,
    ) {
        try {
            engine.prepared.discard()
        } catch (discardFailure: Throwable) {
            failure?.addSuppressed(discardFailure)
                ?: logger.log(Level.WARNING, "Engine ${engine.label} did not discard cleanly", discardFailure)
        }
        try {
            engine.closeClassLoader()
            engine.deleteFiles()
        } catch (closeFailure: Throwable) {
            failure?.addSuppressed(closeFailure)
                ?: logger.log(Level.WARNING, "Could not unload engine ${engine.label}", closeFailure)
        }
    }

    private companion object {
        /**
         * An engine usually stops in less than 30 seconds. The extra time lets
         * the hot reload complete after that.
         */
        val HOT_RELOAD_END_TIMEOUT = 35.seconds
    }
}
