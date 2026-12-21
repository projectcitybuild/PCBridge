package com.projectcitybuild.pcbridge.app.paperplugin.engine

import com.projectcitybuild.pcbridge.app.engineapi.EngineHandover
import com.projectcitybuild.pcbridge.app.engineapi.StopReason
import com.projectcitybuild.pcbridge.app.paperplugin.commands.CommandFingerprint
import com.projectcitybuild.pcbridge.app.paperplugin.commands.CommandMirror
import com.projectcitybuild.pcbridge.app.paperplugin.commands.MirroredCommand
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.util.logging.Level
import java.util.logging.Logger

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
) {
    private val mutex = Mutex()

    /**
     * The command tree that Paper has. Each engine must have this tree.
     */
    private var baseline: CommandFingerprint? = null

    private var active: LoadedEngine? = null

    /**
     * An engine that a hot reload started, but did not make active yet.
     */
    private var starting: LoadedEngine? = null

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
            active = engine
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

            // Do not stop part of the way through the swap.
            return withContext(NonCancellable) { swap(candidate) }
        } finally {
            mutex.unlock()
        }
    }

    /**
     * Stops the active engine when Paper disables the plugin.
     */
    suspend fun disable() {
        if (!mutex.tryLock()) {
            logger.warning("A hot reload is in progress. Stopping the engines that it uses.")
        } else {
            mutex.unlock()
        }
        mirror.unbind()

        val failures = mutableListOf<Throwable>()
        listOfNotNull(starting, active).forEach { engine ->
            stop(engine, StopReason.SERVER_STOP)?.let(failures::add)
            unload(engine)?.let(failures::add)
            engine.deleteFiles()
        }
        starting = null
        active = null
        orphanedHandover = null

        val first = failures.firstOrNull() ?: return
        failures.drop(1).forEach(first::addSuppressed)
        throw first
    }

    private suspend fun swap(candidate: LoadedEngine): HotReloadResult {
        val previous = active
        logger.info("Swapping engine ${previous?.label ?: "(none)"} for ${candidate.label}")

        mirror.unbind()
        active = null
        var stopFailure: Throwable? = null
        val handover = if (previous == null) {
            orphanedHandover ?: EngineHandover.EMPTY
        } else {
            stopFailure = stop(previous, StopReason.SWAP)
            val handover = collectHandover(previous)
            unload(previous)?.let { stopFailure?.addSuppressed(it) ?: run { stopFailure = it } }
            handover
        }
        orphanedHandover = null
        serverHooks.reset()

        val startFailure = start(candidate, handover)
        if (startFailure == null) {
            active = candidate
            previous?.deleteFiles()
            serverHooks.refreshCommands()
            logger.info("Engine ${candidate.label} is active")
            return HotReloadResult.Swapped(candidate.label, stopFailure)
        }

        logger.log(Level.SEVERE, "Engine ${candidate.label} did not start", startFailure)
        // The players stay connected, thus the failed engine must not end
        // their sessions.
        stop(candidate, StopReason.SWAP)?.let(startFailure::addSuppressed)
        unload(candidate)?.let(startFailure::addSuppressed)
        candidate.deleteFiles()
        serverHooks.reset()

        if (previous == null) {
            orphanedHandover = handover
            serverHooks.refreshCommands()
            return HotReloadResult.NoEngineActive(startFailure)
        }
        return rollBack(previous, handover, startFailure)
    }

    private suspend fun rollBack(
        previous: LoadedEngine,
        handover: EngineHandover,
        startFailure: Throwable,
    ): HotReloadResult {
        try {
            val restored = provider.reload(previous)
            val failure = start(restored, handover)
            if (failure != null) {
                stop(restored, StopReason.SWAP)?.let(failure::addSuppressed)
                unload(restored)?.let(failure::addSuppressed)
                restored.deleteFiles()
                serverHooks.reset()
                throw failure
            }
            active = restored
            logger.warning("Engine ${previous.label} is active again")
            return HotReloadResult.RolledBack(previous.label, startFailure)
        } catch (rollbackFailure: Throwable) {
            startFailure.addSuppressed(rollbackFailure)
            orphanedHandover = handover
            logger.log(Level.SEVERE, "Engine ${previous.label} did not start again. No engine is active.", rollbackFailure)
            return HotReloadResult.NoEngineActive(startFailure)
        } finally {
            previous.deleteFiles()
            serverHooks.refreshCommands()
        }
    }

    /**
     * Binds the commands to [engine] and starts it.
     *
     * @return the failure, or null if the engine started.
     */
    private suspend fun start(
        engine: LoadedEngine,
        handover: EngineHandover?,
    ): Throwable? {
        mirror.bind(engine.prepared.commands)
        starting = engine
        return try {
            engine.prepared.start(handover)
            null
        } catch (failure: Throwable) {
            mirror.unbind()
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
     * Gets the handover of a stopped engine. If the engine cannot give it,
     * the next engine authorizes the online players again.
     */
    private fun collectHandover(engine: LoadedEngine): EngineHandover = try {
        engine.prepared.handover()
    } catch (failure: Throwable) {
        logger.log(Level.SEVERE, "Engine ${engine.label} did not give a handover", failure)
        EngineHandover.EMPTY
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
}
