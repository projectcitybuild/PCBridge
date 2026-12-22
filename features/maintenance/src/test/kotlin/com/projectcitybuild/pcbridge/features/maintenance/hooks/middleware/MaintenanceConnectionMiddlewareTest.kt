package com.projectcitybuild.pcbridge.features.maintenance.hooks.middleware

import com.google.gson.JsonElement
import com.google.gson.reflect.TypeToken
import com.projectcitybuild.pcbridge.core.filestorage.JsonFileStorage
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.Authorization
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.PlayerData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.Role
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
    private val unknownPlayer = Authorization(player = null)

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

    private suspend fun connect(authorization: Authorization) = middleware.handle(
        uuid = UUID.randomUUID(),
        ip = InetAddress.getLoopbackAddress(),
        authorization = authorization,
    )

    private fun playerWithRoles(vararg roleTypes: String?) = Authorization(
        player = PlayerData(
            roles = roleTypes.mapIndexed { index, roleType ->
                Role(
                    id = index,
                    name = "Role $index",
                    minecraftName = null,
                    hoverText = null,
                    displayName = null,
                    roleType = roleType,
                    displayPriority = null,
                )
            },
        ),
    )
}
