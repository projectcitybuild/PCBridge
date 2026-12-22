package com.projectcitybuild.pcbridge.runtime.connection.middleware

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionAuthData
import kotlinx.coroutines.test.runTest
import net.kyori.adventure.text.Component
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.net.InetAddress
import java.util.UUID

class ConnectionMiddlewareChainTest {
    private fun middleware(result: ConnectionResult) = object : ConnectionMiddleware {
        override suspend fun handle(
            uuid: UUID,
            ip: InetAddress,
            authorization: MinecraftConnectionAuthData,
        ) = result
    }

    private suspend fun pipe(vararg results: ConnectionResult): ConnectionResult {
        val chain = ConnectionMiddlewareChain()
        chain.register(*results.map(::middleware).toTypedArray())
        return chain.pipe(UUID.randomUUID(), InetAddress.getLoopbackAddress(), MinecraftConnectionAuthData(bans = null, player = null))
    }

    @Test
    fun `denies with the reason of the first middleware that denies`() = runTest {
        val banned = ConnectionResult.Denied(Component.text("banned"))
        val maintenance = ConnectionResult.Denied(Component.text("maintenance"))

        assertEquals(banned, pipe(ConnectionResult.Allowed, banned, ConnectionResult.Allowed, maintenance))
    }

    @Test
    fun `allows if no middleware denies`() = runTest {
        assertEquals(ConnectionResult.Allowed, pipe(ConnectionResult.Allowed, ConnectionResult.Allowed))
    }
}
