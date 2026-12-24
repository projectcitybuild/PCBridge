package com.projectcitybuild.pcbridge.features.moderate.domain.services

import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownReason
import kotlinx.coroutines.test.runTest
import org.bukkit.entity.Player
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.inventory.InventoryView
import org.bukkit.inventory.PlayerInventory
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.util.UUID

class InventoryViewsTest {
    private val viewer = player()
    private val target = player().also {
        val inventory = mock<PlayerInventory>()
        whenever(it.inventory).thenReturn(inventory)
    }
    private val views = InventoryViews()

    @Test
    fun `a viewer without the modify permission cannot click or drag`() {
        open()
        val click = click()
        val drag = mock<InventoryDragEvent>()
        whenever(drag.whoClicked).thenReturn(viewer)

        views.onClick(click)
        views.onDrag(drag)

        verify(click).isCancelled = true
        verify(drag).isCancelled = true
    }

    @Test
    fun `a viewer with the modify permission can click`() {
        whenever(viewer.hasPermission("pcbridge.inventory.modify")).thenReturn(true)
        open()
        val click = click()

        views.onClick(click)

        verify(click, never()).isCancelled = any()
    }

    @Test
    fun `does not restrict a player with no open view`() {
        val click = click()

        views.onClick(click)

        verify(click, never()).isCancelled = any()
    }

    @Test
    fun `closes the view when the target leaves`() {
        open()
        val quit = mock<PlayerQuitEvent>()
        whenever(quit.player).thenReturn(target)

        views.onQuit(quit)

        verify(viewer).closeInventory()
    }

    @Test
    fun `closes the views before the engine stops`() = runTest {
        open()

        views.onShutdown(ShutdownReason.SERVER_STOP)

        verify(viewer).closeInventory()
    }

    private fun open() {
        val view = mock<InventoryView>()
        val inventory = target.inventory
        whenever(viewer.openInventory(inventory)).thenReturn(view)
        views.open(viewer, target)
    }

    private fun click() = mock<InventoryClickEvent>().also {
        whenever(it.whoClicked).thenReturn(viewer)
    }

    private fun player() = mock<Player>().also {
        whenever(it.uniqueId).thenReturn(UUID.randomUUID())
    }
}
