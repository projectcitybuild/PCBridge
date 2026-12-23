package com.projectcitybuild.pcbridge.features.announcements

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.RemoteConfigKeyValues
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.RemoteConfigVersion
import com.projectcitybuild.pcbridge.features.announcements.actions.StartAnnouncementTimer
import com.projectcitybuild.pcbridge.platform.paper.scheduling.SpigotTimer
import com.projectcitybuild.pcbridge.runtime.lifecycle.StartReason
import com.projectcitybuild.pcbridge.runtime.remoteconfig.RemoteConfig
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.bukkit.plugin.java.JavaPlugin
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

class AnnouncementBackgroundServiceTest {
    /**
     * A background service that throws stops the engine.
     */
    @Test
    fun `an interval of zero from PCB does not stop the engine`() = runTest {
        val announcements = RemoteConfigKeyValues.Announcements(intervalInMins = 0, messages = listOf("message"))
        val remoteConfig = mock<RemoteConfig>()
        whenever(remoteConfig.latest)
            .thenReturn(RemoteConfigVersion(1, RemoteConfigKeyValues(announcements = announcements)))
        val timer = SpigotTimer(mock<JavaPlugin>(), StandardTestDispatcher(testScheduler), mock())
        val service = AnnouncementBackgroundService(
            StartAnnouncementTimer(mock(), mock(), remoteConfig, timer, mock()),
        )

        service.start(StartReason.SERVER_START)
    }
}
