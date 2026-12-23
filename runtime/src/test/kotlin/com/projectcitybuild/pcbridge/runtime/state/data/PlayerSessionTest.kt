package com.projectcitybuild.pcbridge.runtime.state.data

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionBadgeData
import com.projectcitybuild.pcbridge.core.testsupport.apiPlayer
import com.projectcitybuild.pcbridge.core.testsupport.apiPlayerData
import com.projectcitybuild.pcbridge.core.testsupport.apiRole
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.LocalDateTime

class PlayerSessionTest {
    private val connectedAt = LocalDateTime.parse("2026-01-01T00:00:00")

    @Test
    fun `a session keeps the API data that features use`() {
        val session = PlayerSession.fromPlayerData(
            data = apiPlayerData(
                player = apiPlayer(id = 7, connectionFlagged = true, lastSeenAt = "2025-12-31T00:00:00.000000Z"),
                roles = listOf(
                    apiRole(
                        name = "Admin",
                        id = 3,
                        minecraftName = "admin",
                        minecraftHoverText = "Hover",
                        minecraftDisplayName = "[Admin]",
                        roleType = "staff",
                        displayPriority = 10,
                    ),
                    apiRole(name = "Member", id = 4),
                ),
                badges = listOf(MinecraftConnectionBadgeData(displayName = "Veteran", unicodeIcon = "*")),
            ),
            connectedAt = connectedAt,
        )

        assertEquals(
            PlayerSession(
                synced = PlayerSyncedState.Valid(
                    player = PlayerProfile(id = 7, lastSeenAt = "2025-12-31T00:00:00.000000Z", connectionFlagged = true),
                    roles = listOf(
                        PlayerRole(3, "Admin", "admin", "Hover", "[Admin]", "staff", 10),
                        PlayerRole(id = 4, name = "Member"),
                    ),
                    badges = listOf(PlayerBadge("Veteran", "*")),
                ),
                connectedAt = connectedAt,
            ),
            session,
        )
    }

    @Test
    fun `a session without API data is unavailable`() {
        assertEquals(
            PlayerSession(PlayerSyncedState.Unavailable, connectedAt),
            PlayerSession.fromPlayerData(data = null, connectedAt = connectedAt),
        )
    }
}
