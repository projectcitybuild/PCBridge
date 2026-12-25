package com.projectcitybuild.pcbridge.features.cosmetics.loadout

import com.projectcitybuild.pcbridge.features.cosmetics.catalogue.CosmeticCatalogue
import com.projectcitybuild.pcbridge.features.cosmetics.catalogue.CosmeticSlot
import com.projectcitybuild.pcbridge.features.cosmetics.catalogue.cosmeticDefinition
import com.projectcitybuild.pcbridge.runtime.state.data.Loadout
import com.projectcitybuild.pcbridge.runtime.state.data.OwnedCosmetic
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSession
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSyncedState
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.UUID

class LoadoutsTest {
    private val trail = CosmeticSlot("trail", "Trail") { it.text("style", 20) }
    private val pet = CosmeticSlot("pet", "Pet") { it.integer("style", 1..9) }
    private val definitions = listOf(
        cosmeticDefinition("trail.flame", """{"style": "flame style"}"""),
        cosmeticDefinition("trail.snow", """{"style": "snow style"}"""),
        cosmeticDefinition("pet.cat", """{"style": 9}"""),
    )
    private val catalogue = CosmeticCatalogue(listOf(trail, pet)).also { runBlocking { it.update(definitions) } }

    private var now = Instant.parse("2026-05-10T12:00:00Z")
    private val clock = object : Clock() {
        override fun instant() = now

        override fun getZone() = ZoneOffset.UTC

        override fun withZone(zone: java.time.ZoneId) = this
    }

    private val player = UUID.randomUUID()
    private val session = SessionStore()
    private val recorded = mutableListOf<Loadout>()
    private var isStorageBroken = false
    private val loadouts = Loadouts(
        catalogue = catalogue,
        session = session,
        recorder = { _, loadout ->
            check(!isStorageBroken) { "Storage is broken" }
            recorded.add(loadout)
        },
        clock = clock,
    )

    private val everything = listOf("trail.flame", "trail.snow", "pet.cat").map { OwnedCosmetic(it) }

    private suspend fun connect(
        cosmetics: List<OwnedCosmetic> = everything,
        loadout: Loadout? = null,
    ) = connect(PlayerSyncedState.Valid(cosmetics = cosmetics, loadout = loadout))

    private suspend fun connect(synced: PlayerSyncedState) {
        session.mutate { it.copy(players = mapOf(player to PlayerSession(synced, LocalDateTime.MIN))) }
    }

    private suspend fun leave() {
        session.mutate { it.copy(players = emptyMap()) }
        loadouts.onPlayerLeft(player)
    }

    @Test
    fun `a new cosmetic replaces only the cosmetic in the same slot`() = runTest {
        connect(loadout = Loadout(listOf("trail.flame", "pet.cat"), now.minusSeconds(60)))

        assertEquals(EquipResult.EQUIPPED, loadouts.equip(player, "trail.snow"))

        assertEquals("snow style", loadouts.worn(player, trail))
        assertEquals(9, loadouts.worn(player, pet))
        assertEquals(Loadout(listOf("pet.cat", "trail.snow"), now), recorded.single())
    }

    @Test
    fun `a player cannot equip a cosmetic that they do not own, or that does not exist`() = runTest {
        connect(cosmetics = listOf(OwnedCosmetic("trail.flame"), OwnedCosmetic("pet.dragon")))

        assertEquals(EquipResult.NOT_OWNED, loadouts.equip(player, "trail.snow"))
        assertEquals(EquipResult.UNKNOWN_COSMETIC, loadouts.equip(player, "pet.dragon"))
        assertEquals(emptyList<Loadout>(), recorded)
    }

    @Test
    fun `a player without data from PCB cannot change the loadout, which PCB still has`() = runTest {
        connect(PlayerSyncedState.Unavailable)

        assertEquals(EquipResult.PLAYER_DATA_UNAVAILABLE, loadouts.equip(player, "trail.flame"))
        assertFalse(loadouts.unequip(player, trail))
        assertEquals(emptyList<Loadout>(), recorded)
    }

    @Test
    fun `a cosmetic stops at its expiry time, and comes back when the player renews it`() = runTest {
        val expiresAt = now.plusSeconds(10)
        val loadout = Loadout(listOf("trail.flame"), now)
        connect(cosmetics = listOf(OwnedCosmetic("trail.flame", expiresAt)), loadout = loadout)

        now = expiresAt.minusMillis(1)
        assertEquals("flame style", loadouts.worn(player, trail))

        now = expiresAt
        assertNull(loadouts.worn(player, trail))
        assertEquals(EquipResult.NOT_OWNED, loadouts.equip(player, "trail.flame"))

        connect(cosmetics = listOf(OwnedCosmetic("trail.flame", expiresAt.plusSeconds(10))), loadout = loadout)
        assertEquals("flame style", loadouts.worn(player, trail))
    }

    @Test
    fun `a player who wears a cosmetic gets its new style when PCB changes it`() = runTest {
        connect(loadout = Loadout(listOf("trail.flame"), now))
        assertEquals("flame style", loadouts.worn(player, trail))

        catalogue.update(listOf(cosmeticDefinition("trail.flame", """{"style": "new style"}""")))
        assertEquals("new style", loadouts.worn(player, trail))
    }

    @Test
    fun `a refund removes the cosmetic immediately`() = runTest {
        connect(loadout = Loadout(listOf("trail.flame"), now))
        assertEquals("flame style", loadouts.worn(player, trail))

        connect(cosmetics = emptyList(), loadout = Loadout(listOf("trail.flame"), now))

        assertNull(loadouts.worn(player, trail))
    }

    @Test
    fun `cosmetics of a newer version stay in the loadout until the player changes that slot`() = runTest {
        connect(loadout = Loadout(listOf("trail.aurora", "hat.crown"), now.minusSeconds(60)))

        loadouts.equip(player, "trail.flame")

        assertEquals(listOf("hat.crown", "trail.flame"), recorded.single().cosmeticIds)
    }

    @Test
    fun `unequip empties the slot one time`() = runTest {
        connect(loadout = Loadout(listOf("trail.flame"), now.minusSeconds(60)))

        assertTrue(loadouts.unequip(player, trail))
        assertFalse(loadouts.unequip(player, trail))

        assertNull(loadouts.worn(player, trail))
        assertEquals(emptyList<String>(), recorded.single().cosmeticIds)
    }

    @Test
    fun `each change is later than the change before, also in the same millisecond`() = runTest {
        connect(loadout = Loadout(emptyList(), now.plusSeconds(5)))

        loadouts.equip(player, "trail.flame")
        loadouts.equip(player, "trail.snow")

        assertEquals(listOf(now.plusMillis(5001), now.plusMillis(5002)), recorded.map { it.changedAt })
    }

    @Test
    fun `changes at the same time do not remove each other`() = runTest {
        connect()

        listOf("trail.flame", "pet.cat").map { async { loadouts.equip(player, it) } }.awaitAll()

        assertEquals("flame style", loadouts.worn(player, trail))
        assertEquals(9, loadouts.worn(player, pet))
    }

    @Test
    fun `the loadout does not change if it cannot be saved`() = runTest {
        connect(loadout = Loadout(listOf("trail.flame"), now.minusSeconds(60)))
        isStorageBroken = true

        assertTrue(runCatching { loadouts.equip(player, "trail.snow") }.isFailure)

        assertEquals("flame style", loadouts.worn(player, trail))
    }

    @Test
    fun `old data from PCB does not undo a change that waits in the outbox`() = runTest {
        val old = Loadout(listOf("trail.flame"), now.minusSeconds(60))
        connect(loadout = old)
        loadouts.equip(player, "trail.snow")

        connect(loadout = old)
        assertEquals("snow style", loadouts.worn(player, trail))

        leave()
        connect(loadout = old)
        assertEquals("snow style", loadouts.worn(player, trail))
    }

    @Test
    fun `the loadout of PCB applies after the change was sent and the player left`() = runTest {
        val old = Loadout(listOf("trail.flame"), now.minusSeconds(60))
        connect(loadout = old)
        loadouts.equip(player, "trail.snow")

        leave()
        loadouts.onRecorded(player, recorded.single().changedAt)
        connect(loadout = old)

        assertEquals("flame style", loadouts.worn(player, trail))
    }
}
