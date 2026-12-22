package com.projectcitybuild.pcbridge.features.bans.domain.actions

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionAuthData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionBansData
import com.projectcitybuild.pcbridge.features.bans.domain.Stubs
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class CheckBanTest {
    private lateinit var useCase: CheckBan

    @BeforeEach
    fun setUp() {
        useCase = CheckBan()
    }

    @Test
    fun `should deny if player is banned`() =
        runTest {
            val ban = Stubs.playerBan()
            val result = useCase.check(
                MinecraftConnectionAuthData(bans = MinecraftConnectionBansData(uuid = ban, ip = null), player = null),
            )
            assertEquals(CheckBan.Ban.UUID(ban), result)
        }

    @Test
    fun `should not deny if player ban is inactive`() =
        runTest {
            val ban = Stubs.playerBan().copy(
                unbannedAt = "2024-01-02T00:00:00.000000Z",
            )
            val result = useCase.check(
                MinecraftConnectionAuthData(bans = MinecraftConnectionBansData(uuid = ban, ip = null), player = null),
            )
            assertNull(result)
        }

    @Test
    fun `should deny if IP is banned`() =
        runTest {
            val ban = Stubs.ipBan()
            val result =
                useCase.check(
                    MinecraftConnectionAuthData(bans = MinecraftConnectionBansData(uuid = null, ip = ban), player = null),
                )
            assertEquals(CheckBan.Ban.IP(ban), result)
        }

    @Test
    fun `should not deny if IP ban is inactive`() =
        runTest {
            val ban =
                Stubs.ipBan().copy(
                    unbannedAt = "2024-01-02T00:00:00.000000Z",
                )
            val result =
                useCase.check(
                    MinecraftConnectionAuthData(bans = MinecraftConnectionBansData(uuid = null, ip = ban), player = null),
                )
            assertNull(result)
        }

    @Test
    fun `should allow if not banned`() =
        runTest {
            val result =
                useCase.check(
                    MinecraftConnectionAuthData(bans = null, player = null),
                )
            assertNull(result)
        }
}
