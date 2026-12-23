package com.projectcitybuild.pcbridge.runtime.remoteconfig

import com.google.gson.reflect.TypeToken
import com.projectcitybuild.pcbridge.core.filestorage.JsonFileStorage
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.RemoteConfigKeyValues
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.RemoteConfigVersion
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.ConfigHttpService
import com.projectcitybuild.pcbridge.platform.paper.events.SpigotEventBroadcaster
import kotlinx.coroutines.test.runTest
import org.bukkit.event.Event
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.io.File
import java.io.IOException

class RemoteConfigTest {
    @TempDir
    lateinit var directory: File

    private val service = mock<ConfigHttpService>()
    private val broadcaster = mock<SpigotEventBroadcaster>()

    private fun remoteConfig() = RemoteConfig(
        configHttpService = service,
        eventBroadcaster = broadcaster,
        file = directory.resolve("remote_config.json"),
        fileStorage = JsonFileStorage(typeToken = object : TypeToken<RemoteConfigVersion>() {}),
        errorTracker = mock(),
    )

    @Test
    fun `only a change after initialization is broadcast`() = runTest {
        val first = RemoteConfigVersion(1, RemoteConfigKeyValues())
        val next = RemoteConfigVersion(2, RemoteConfigKeyValues(motd = "updated"))
        whenever(service.get()).thenReturn(first, first, next)
        val remoteConfig = remoteConfig()

        assertEquals(first, remoteConfig.initialize())
        remoteConfig.fetch()
        verify(broadcaster, never()).broadcast(any())

        remoteConfig.fetch()

        val events = argumentCaptor<Event>()
        verify(broadcaster).broadcast(events.capture())
        val updated = events.firstValue as RemoteConfigUpdatedEvent
        assertEquals(first, updated.prev)
        assertEquals(next, updated.next)
        assertEquals(next, remoteConfig.latest)
    }

    @Test
    fun `a refresh does not replace an update that arrives during its request`() = runTest {
        val first = RemoteConfigVersion(1, RemoteConfigKeyValues())
        val update = RemoteConfigVersion(2, RemoteConfigKeyValues(motd = "updated"))
        val remoteConfig = remoteConfig()
        whenever(service.get()).thenReturn(first)
        remoteConfig.initialize()
        service.stub {
            onBlocking { get() } doSuspendableAnswer {
                remoteConfig.set(update)
                first
            }
        }

        remoteConfig.refresh()

        assertEquals(update, remoteConfig.latest)
    }

    @Test
    fun `initialization uses the last known configuration when the API is down`() = runTest {
        val known = RemoteConfigVersion(7, RemoteConfigKeyValues(motd = "last known"))
        whenever(service.get()).thenReturn(known)
        remoteConfig().initialize()
        whenever(service.get()).thenAnswer { throw IOException("offline") }

        val afterRestart = remoteConfig()
        afterRestart.initialize()

        assertEquals(known, afterRestart.latest)
    }

    /**
     * No engine is active during a rollback, thus it must not wait for PCB.
     */
    @Test
    fun `initialization can use the last known configuration without a request`() = runTest {
        val known = RemoteConfigVersion(7, RemoteConfigKeyValues(motd = "last known"))
        val newer = RemoteConfigVersion(8, RemoteConfigKeyValues(motd = "newer"))
        whenever(service.get()).thenReturn(known, newer)
        remoteConfig().initialize()

        val afterRollback = remoteConfig()
        afterRollback.initialize(preferSaved = true)
        assertEquals(known, afterRollback.latest)

        directory.resolve("remote_config.json").writeText("{ not json")
        val withDamagedFile = remoteConfig()
        withDamagedFile.initialize(preferSaved = true)
        assertEquals(newer, withDamagedFile.latest)
    }

    @Test
    fun `initialization uses the default configuration when there is no known configuration`() = runTest {
        whenever(service.get()).thenAnswer { throw IOException("offline") }

        val remoteConfig = remoteConfig()
        remoteConfig.initialize()

        assertEquals(RemoteConfigKeyValues(), remoteConfig.latest.config)
    }
}
