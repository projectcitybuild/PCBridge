package com.projectcitybuild.pcbridge.features.cosmetics.moments.domain

import com.projectcitybuild.pcbridge.features.cosmetics.sessions.TimedSessions
import com.projectcitybuild.pcbridge.features.cosmetics.settings.CosmeticSettings
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticFrame
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticLoad
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticTickHandler
import com.projectcitybuild.pcbridge.features.cosmetics.visibility.ViewerSet
import net.kyori.adventure.bossbar.BossBar
import org.bukkit.Server
import org.bukkit.entity.Player
import java.time.Clock
import java.time.Duration

/**
 * Runs one moment at a time. Use it only on the main thread.
 *
 * A player who hides the effects of other players gets only the announcement. A
 * moment stops in a hot reload.
 */
class MomentDirector(
    private val server: Server,
    private val settings: CosmeticSettings,
    private val shows: Map<Moment, MomentShow>,
    private val clock: Clock = Clock.systemUTC(),
) : CosmeticTickHandler {
    private class Running(
        val moment: Moment,
        val bar: BossBar,
    ) {
        val viewers = ViewerSet()
    }

    private val sessions = TimedSessions<Unit, Running>(clock)

    /**
     * @param sponsor The name of the player who paid for the moment, or null.
     * @return false if a moment is already in progress.
     */
    fun start(
        moment: Moment,
        sponsor: String? = null,
    ): Boolean {
        sessions.endExpired().values.forEach { it.hide() }
        if (sessions[Unit] != null) return false

        val bar = BossBar.bossBar(moment.bar, 1f, BossBar.Color.PURPLE, BossBar.Overlay.PROGRESS)
        sessions.start(Unit, Running(moment, bar), moment.duration)
        val announcement = moment.announcement(sponsor)
        server.onlinePlayers.forEach { it.sendMessage(announcement) }
        return true
    }

    /**
     * @return false if no moment is in progress.
     */
    fun end(): Boolean {
        val running = sessions.end(Unit) ?: return false
        running.hide()
        return true
    }

    override fun tick(frame: CosmeticFrame) {
        if (!frame.isEvery(FRAMES)) return

        sessions.endExpired().values.forEach { it.hide() }
        val session = sessions.all[Unit] ?: return
        val running = session.value
        val viewers = frame.players.map { it.player }.filter { settings.showsOthers(it.uniqueId) }

        val change = running.viewers.update(viewers)
        change.added.forEach { it.showBossBar(running.bar) }
        change.removed.forEach { it.hideBossBar(running.bar) }
        val remaining = Duration.between(clock.instant(), session.endsAt).toMillis()
        running.bar.progress((remaining.toFloat() / running.moment.duration.inWholeMilliseconds).coerceIn(0f, 1f))

        if (frame.load == CosmeticLoad.PAUSED || viewers.isEmpty()) return
        shows.getValue(running.moment).play(viewers)
    }

    override fun stop() {
        end()
    }

    private fun Running.hide() = viewers.clear().forEach { player: Player -> player.hideBossBar(bar) }

    private companion object {
        const val FRAMES = 8
    }
}
