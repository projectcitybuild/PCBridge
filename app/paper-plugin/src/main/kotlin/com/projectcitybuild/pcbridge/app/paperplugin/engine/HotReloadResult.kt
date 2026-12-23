package com.projectcitybuild.pcbridge.app.paperplugin.engine

import com.projectcitybuild.pcbridge.app.paperplugin.commands.CommandFingerprintDiff
import kotlin.time.Duration

sealed interface HotReloadResult {
    /**
     * The new engine is active.
     *
     * @param stopFailure The failure of the old engine to stop, if any.
     * @param leakedEngines The number of engines of earlier hot reloads that a
     * garbage collection should have removed from the memory, but did not.
     * @param interruption The time during which no engine was active.
     */
    data class Swapped(
        val label: String,
        val stopFailure: Throwable?,
        val leakedEngines: Int = 0,
        val interruption: Duration = Duration.ZERO,
    ) : HotReloadResult

    /**
     * The command tree of the new engine is different. The old engine is
     * still active. Restart the server to use the new engine.
     */
    data class CommandsChanged(
        val label: String,
        val diff: CommandFingerprintDiff,
    ) : HotReloadResult

    /**
     * The new engine did not load. The old engine is still active.
     */
    data class LoadFailed(
        val failure: Throwable,
    ) : HotReloadResult

    /**
     * The new engine did not start. The old engine started again.
     */
    data class RolledBack(
        val label: String,
        val failure: Throwable,
    ) : HotReloadResult

    /**
     * The new engine did not start, and the old engine did not start again.
     * No engine is active.
     */
    data class NoEngineActive(
        val failure: Throwable,
    ) : HotReloadResult

    /**
     * A different hot reload is in progress.
     */
    data object InProgress : HotReloadResult
}
