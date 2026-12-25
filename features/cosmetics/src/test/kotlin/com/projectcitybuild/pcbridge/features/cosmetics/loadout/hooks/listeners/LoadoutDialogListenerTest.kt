package com.projectcitybuild.pcbridge.features.cosmetics.loadout.hooks.listeners

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.features.cosmetics.catalogue.CosmeticCatalogue
import com.projectcitybuild.pcbridge.features.cosmetics.catalogue.CosmeticSlot
import com.projectcitybuild.pcbridge.features.cosmetics.catalogue.cosmeticDefinition
import com.projectcitybuild.pcbridge.features.cosmetics.loadout.LoadoutPermissions
import com.projectcitybuild.pcbridge.features.cosmetics.loadout.Loadouts
import com.projectcitybuild.pcbridge.features.cosmetics.loadout.hooks.dialogs.LoadoutAction
import com.projectcitybuild.pcbridge.features.cosmetics.loadout.hooks.dialogs.LoadoutDialog
import com.projectcitybuild.pcbridge.features.cosmetics.settings.CosmeticSettings
import com.projectcitybuild.pcbridge.runtime.state.data.OwnedCosmetic
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSession
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSyncedState
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import io.papermc.paper.connection.PlayerGameConnection
import io.papermc.paper.event.player.PlayerCustomClickEvent
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import net.kyori.adventure.key.Key
import org.bukkit.entity.Player
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import java.time.LocalDateTime
import java.util.UUID

class LoadoutDialogListenerTest {
    private val trail = CosmeticSlot("trail", "Trail") { it.text("style", 20) }
    private val catalogue = CosmeticCatalogue(listOf(trail)).also {
        val definitions = listOf(
            cosmeticDefinition("trail.flame", """{"style": "flame style"}"""),
            cosmeticDefinition("trail.snow", """{"style": "snow style"}"""),
        )
        runBlocking { it.update(definitions) }
    }
    private val session = SessionStore()
    private val loadouts = Loadouts(catalogue, session, recorder = { _, _ -> })
    private val settings = mock<CosmeticSettings>()
    private val dialog = mock<LoadoutDialog>()
    private val listener = LoadoutDialogListener(catalogue, loadouts, settings, dialog)
    private val player = mock<Player>().also {
        whenever(it.uniqueId).thenReturn(UUID.randomUUID())
        whenever(it.hasPermission(LoadoutPermissions.USE.node)).thenReturn(true)
    }

    private suspend fun click(key: Key) {
        val synced = PlayerSyncedState.Valid(cosmetics = listOf(OwnedCosmetic("trail.flame")))
        if (player.uniqueId !in session.state.players) {
            session.mutate { it.copy(players = mapOf(player.uniqueId to PlayerSession(synced, LocalDateTime.MIN))) }
        }
        val connection = mock<PlayerGameConnection>()
        whenever(connection.player).thenReturn(player)
        val event = mock<PlayerCustomClickEvent>()
        whenever(event.identifier).thenReturn(key)
        whenever(event.commonConnection).thenReturn(connection)
        listener.onPlayerCustomClickEvent(event)
    }

    @Test
    fun `the buttons put on and remove a cosmetic`() = runTest {
        click(LoadoutAction.Equip("trail.flame").toKey())
        assertEquals("flame style", loadouts.worn(player.uniqueId, trail))

        click(LoadoutAction.Unequip("trail").toKey())
        assertNull(loadouts.worn(player.uniqueId, trail))
    }

    @Test
    fun `a forged click cannot equip a cosmetic that the player did not buy`() = runTest {
        click(LoadoutAction.Equip("trail.snow").toKey())

        assertNull(loadouts.worn(player.uniqueId, trail))
        verify(player).sendMessage(l10n.loadout.errorNotOwned)
    }

    @Test
    fun `a forged click without permission does nothing`() = runTest {
        whenever(player.hasPermission(LoadoutPermissions.USE.node)).thenReturn(false)

        click(LoadoutAction.Equip("trail.flame").toKey())
        click(LoadoutAction.ShowOthers(false).toKey())

        assertNull(loadouts.worn(player.uniqueId, trail))
        verify(settings, never()).setShowsOthers(any(), any())
    }

    @Test
    fun `a forged click with an incorrect key does nothing`() = runTest {
        listOf("equip", "equip/", "unequip/none", "slot/none", "others/maybe", "delete/trail").forEach {
            click(Key.key("pcbridge", "dialogs/loadout/$it"))
        }
        click(Key.key("other", "dialogs/loadout/equip/trail.flame"))

        assertNull(loadouts.worn(player.uniqueId, trail))
        verifyNoInteractions(settings, dialog)
    }
}
