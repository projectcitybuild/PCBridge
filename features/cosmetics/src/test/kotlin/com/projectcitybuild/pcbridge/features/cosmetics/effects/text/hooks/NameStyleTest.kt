package com.projectcitybuild.pcbridge.features.cosmetics.effects.text.hooks

import com.projectcitybuild.pcbridge.core.testsupport.MutableClock
import com.projectcitybuild.pcbridge.features.cosmetics.catalogue.CosmeticCatalogue
import com.projectcitybuild.pcbridge.features.cosmetics.catalogue.cosmeticDefinition
import com.projectcitybuild.pcbridge.features.cosmetics.effects.text.domain.TextSlots
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticFrame
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticLoad
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.FramePlayer
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.Movement
import com.projectcitybuild.pcbridge.features.cosmetics.wardrobe.Wardrobe
import com.projectcitybuild.pcbridge.runtime.playername.DisplayNameRenderer
import com.projectcitybuild.pcbridge.runtime.state.data.Loadout
import com.projectcitybuild.pcbridge.runtime.state.data.OwnedCosmetic
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerProfile
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSession
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSyncedState
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Location
import org.bukkit.entity.Player
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID

class NameStyleTest {
    private val expiresAt = Instant.parse("2026-05-10T12:00:00Z")
    private val clock = MutableClock(expiresAt.minusSeconds(1))
    private val session = SessionStore()
    private val catalogue = CosmeticCatalogue(TextSlots.all).also {
        val definitions = listOf(
            cosmeticDefinition("name_color.sunset", """{"colors": ["#FF8A5C", "#F7729F"]}"""),
            cosmeticDefinition("tab_name.starlight", """{"colors": ["#FFE59A"], "prefix": "✦ ", "suffix": " ✦"}"""),
        )
        runBlocking { it.update(definitions) }
    }
    private val wardrobe = Wardrobe(catalogue, session, { _, _ -> }, clock)
    private val styler = CosmeticNameStyler(wardrobe)
    private val updater = NameStyleUpdater(
        wardrobe = wardrobe,
        session = session,
        renderer = DisplayNameRenderer(mock(), stylers = { listOf(styler) }),
        launch = { work -> runBlocking { work() } },
    )
    private val names = mutableListOf<Component>()
    private val player = mock<Player> {
        on { displayName(any()) } doAnswer { names.add(it.getArgument(0)).let { } }
    }.also {
        whenever(it.uniqueId).thenReturn(UUID.randomUUID())
        whenever(it.name).thenReturn("Alex")
    }

    private suspend fun connect() {
        val synced = PlayerSyncedState.Valid(
            player = PlayerProfile(id = 1, nickname = "§cBuilder"),
            cosmetics = listOf(OwnedCosmetic("name_color.sunset", expiresAt), OwnedCosmetic("tab_name.starlight")),
            loadout = Loadout(listOf("name_color.sunset", "tab_name.starlight"), clock.instant()),
        )
        session.mutate { it.copy(players = mapOf(player.uniqueId to PlayerSession(synced, LocalDateTime.MIN))) }
    }

    private fun tick() = updater.tick(
        CosmeticFrame(0, CosmeticLoad.FULL, listOf(FramePlayer(player, Location(null, 0.0, 0.0, 0.0), Movement.IDLE, mock()))),
    )

    private fun Component.plain() = PlainTextComponentSerializer.plainText().serialize(this)

    @Test
    fun `the name color applies one time, and goes away when it expires`() = runTest {
        connect()
        repeat(2) { tick() }
        assertEquals(1, names.size)

        clock.current = expiresAt
        repeat(2) { tick() }

        assertEquals(2, names.size)
        assertEquals(listOf("Builder", "Builder"), names.map { it.plain() })
        assertEquals(
            "§cBuilder",
            names.last().let {
                net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection().serialize(it)
            },
        )
        assertNotEquals(names.first(), names.last())
    }

    @Test
    fun `a player without a style keeps the display name that another plugin set`() {
        tick()

        assertEquals(emptyList<Component>(), names)
    }

    @Test
    fun `the tab list style has the letters of the nickname`() = runTest {
        connect()

        assertEquals("✦ Builder ✦", styler.tabName(player, Component.text("Builder")).plain())
    }
}
