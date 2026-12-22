package com.projectcitybuild.pcbridge.features.watchdog.listeners

import com.projectcitybuild.pcbridge.core.observability.errors.ErrorTracker
import com.projectcitybuild.pcbridge.features.watchdog.FakeMinecraftDispatcher
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.WatchdogAlert
import com.projectcitybuild.pcbridge.features.watchdog.domain.rules.OutOfRangeStackSizeRule
import com.projectcitybuild.pcbridge.features.watchdog.domain.services.AlertReporter
import com.projectcitybuild.pcbridge.features.watchdog.domain.services.InventoryIntegrityScanner
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.PlayerInventory
import org.bukkit.plugin.java.JavaPlugin
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.kotlin.argThat
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import java.util.UUID
import java.util.logging.Logger

class InventoryScanJoinListenerTest {
    private val logger = Logger.getLogger("InventoryScanJoinListenerTest")
    private val plugin = mock<JavaPlugin>().also {
        whenever(it.logger).thenReturn(logger)
    }
    private val inventory = mock<PlayerInventory>().also {
        whenever(it.armorContents).thenReturn(emptyArray())
    }
    private val player = mock<Player>().also {
        whenever(it.name).thenReturn("Steve")
        whenever(it.isOnline).thenReturn(true)
        whenever(it.inventory).thenReturn(inventory)
    }
    private val errorTracker = mock<ErrorTracker>()
    private val alerts = mutableListOf<Pair<Player, WatchdogAlert>>()
    private val reporter = object : AlertReporter {
        override suspend fun alert(
            player: Player,
            alert: WatchdogAlert,
        ): UUID? {
            alerts += player to alert
            return null
        }
    }

    @Test
    fun `reports a player who joins with an invalid item`() = runTest {
        holds(item(amount = 65))

        join()

        val (reported, alert) = alerts.single()
        assertEquals(player, reported)
        assertEquals("inventory[0]", alert.findings.single().location)
    }

    @Test
    fun `does not report a player whose items are valid`() = runTest {
        holds(item(amount = 64))

        join()

        assertEquals(emptyList<Pair<Player, WatchdogAlert>>(), alerts)
        verifyNoInteractions(errorTracker)
    }

    @Test
    fun `does not read the inventory of a player who left immediately`() = runTest {
        holds(item(amount = 65))
        whenever(player.isOnline).thenReturn(false)

        join()

        assertEquals(emptyList<Pair<Player, WatchdogAlert>>(), alerts)
        verifyNoInteractions(inventory)
    }

    @Test
    fun `a scan failure is tracked and does not fail the join`() = runTest {
        whenever(player.inventory).thenThrow(IllegalStateException("unreadable inventory"))

        join()

        // Coroutines can copy an exception, thus compare the message.
        verify(errorTracker).reportSafely(argThat { message == "unreadable inventory" })
    }

    private suspend fun TestScope.join() {
        FakeMinecraftDispatcher.install(StandardTestDispatcher(testScheduler))
        val scanner = InventoryIntegrityScanner(
            logger = logger,
            itemIntegrityRules = listOf(OutOfRangeStackSizeRule),
            nanoTime = { 0L },
            potionRules = { emptyList() },
        )
        val event = mock<PlayerJoinEvent>()
        whenever(event.player).thenReturn(player)

        InventoryScanJoinListener(scanner, reporter, plugin, errorTracker).onPlayerJoin(event)
    }

    private fun holds(item: ItemStack) {
        whenever(inventory.storageContents).thenReturn(arrayOf(item))
    }

    private fun item(amount: Int) = mock<ItemStack>().also {
        whenever(it.type).thenReturn(Material.STONE)
        whenever(it.amount).thenReturn(amount)
        whenever(it.maxStackSize).thenReturn(64)
    }
}
