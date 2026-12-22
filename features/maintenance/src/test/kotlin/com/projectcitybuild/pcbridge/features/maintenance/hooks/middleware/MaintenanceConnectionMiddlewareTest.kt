package com.projectcitybuild.pcbridge.features.maintenance.hooks.middleware

import com.google.gson.JsonElement
import com.google.gson.reflect.TypeToken
import com.projectcitybuild.pcbridge.core.filestorage.JsonFileStorage
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionAuthData
import com.projectcitybuild.pcbridge.core.testsupport.apiPlayerData
import com.projectcitybuild.pcbridge.core.testsupport.apiRole
import com.projectcitybuild.pcbridge.features.maintenance.domain.data.MaintenanceState
import com.projectcitybuild.pcbridge.features.maintenance.domain.data.maintenanceStateKey
import com.projectcitybuild.pcbridge.runtime.connection.middleware.ConnectionResult
import com.projectcitybuild.pcbridge.runtime.state.store.Store
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File
import java.net.InetAddress
import java.util.UUID

class MaintenanceConnectionMiddlewareTest {
    private val store = Store(File("unused.json"), JsonFileStorage(object : TypeToken<Map<String, JsonElement>>() {}))
    private val middleware = MaintenanceConnectionMiddleware(store)

    private val staff = playerWithRoles("member", "staff")
    private val member = playerWithRoles("member", null)
    private val unknownPlayer = MinecraftConnectionAuthData(bans = null, player = null)

    @Test
    fun `only staff can connect during maintenance`() = runTest {
        store.mutate(maintenanceStateKey) { MaintenanceState(enabled = true) }

        assertEquals(ConnectionResult.Allowed, connect(staff))
        assertTrue(connect(member) is ConnectionResult.Denied)
        assertTrue(connect(unknownPlayer) is ConnectionResult.Denied)
    }

    @Test
    fun `everyone can connect outside of maintenance`() = runTest {
        listOf(staff, member, unknownPlayer).forEach { authorization ->
            assertEquals(ConnectionResult.Allowed, connect(authorization))
        }
    }

    private suspend fun connect(authorization: MinecraftConnectionAuthData) = middleware.handle(
        uuid = UUID.randomUUID(),
        ip = InetAddress.getLoopbackAddress(),
        authorization = authorization,
    )

    private fun playerWithRoles(vararg roleTypes: String?) = MinecraftConnectionAuthData(
        bans = null,
        player = apiPlayerData(
            roles = roleTypes.mapIndexed { index, roleType ->
                apiRole(name = "Role $index", roleType = roleType)
            },
        ),
    )
}
