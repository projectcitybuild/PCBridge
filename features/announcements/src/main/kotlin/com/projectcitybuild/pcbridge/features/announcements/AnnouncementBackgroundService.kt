package com.projectcitybuild.pcbridge.features.announcements

import com.projectcitybuild.pcbridge.features.announcements.actions.StartAnnouncementTimer
import com.projectcitybuild.pcbridge.runtime.lifecycle.BackgroundService
import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownReason
import com.projectcitybuild.pcbridge.runtime.lifecycle.StartReason

class AnnouncementBackgroundService(
    private val announcementTimer: StartAnnouncementTimer,
) : BackgroundService {
    override val priority = 500

    override suspend fun start(reason: StartReason) = announcementTimer.start()

    // The engine stops the timer, and waits for an announcement in progress.
    override suspend fun stop(reason: ShutdownReason) = Unit
}
