package com.projectcitybuild.pcbridge.runtime.connection

import com.projectcitybuild.pcbridge.platform.paper.scheduling.SpigotTimer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.bukkit.Server
import org.bukkit.entity.Player
import org.junit.jupiter.api.Test
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.io.IOException
import java.util.UUID

class OnlinePlayersReporterTest {
    private val server = mock<Server>()
    private val repository = mock<ConnectionRepository>()
    private val reporter = OnlinePlayersReporter(
        server = server,
        connectionRepository = repository,
        timer = mock<SpigotTimer>(),
        minecraftDispatcher = { Dispatchers.Unconfined },
    )

    @Test
    fun `reports every online player`() = runTest {
        val uuids = listOf(UUID.randomUUID(), UUID.randomUUID())
        val players = uuids.map { uuid -> mock<Player>().also { whenever(it.uniqueId).thenReturn(uuid) } }
        doReturn(players).whenever(server).onlinePlayers

        reporter.report()

        verify(repository).reportOnline(uuids)
    }

    @Test
    fun `reports an empty server, so that PCB can see that the server is up`() = runTest {
        doReturn(emptyList<Player>()).whenever(server).onlinePlayers

        reporter.report()

        verify(repository).reportOnline(emptyList())
    }

    @Test
    fun `does not throw when PCB cannot be reached`() = runTest {
        doReturn(emptyList<Player>()).whenever(server).onlinePlayers
        whenever(repository.reportOnline(emptyList())).thenAnswer { throw IOException("offline") }

        reporter.report()
    }
}
