package com.projectcitybuild.pcbridge.features.audit.listeners

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.ItemContentAuditMetadata
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.StoreItemContentAuditRequest.ContentType
import com.projectcitybuild.pcbridge.features.audit.domain.services.ItemTextAuditService
import com.projectcitybuild.pcbridge.features.building.domain.data.ItemRenamedEvent
import kotlinx.coroutines.test.runTest
import net.kyori.adventure.text.Component
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.block.Block
import org.bukkit.entity.HumanEntity
import org.bukkit.entity.Player
import org.bukkit.event.block.SignChangeEvent
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.player.PlayerEditBookEvent
import org.bukkit.inventory.AnvilInventory
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.BookMeta
import org.bukkit.inventory.meta.ItemMeta
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.verifyNoMoreInteractions
import org.mockito.kotlin.any
import org.mockito.kotlin.whenever
import java.util.UUID

class ItemTextAuditListenerTest {
    private val auditService = mock(ItemTextAuditService::class.java)
    private val listener = ItemTextAuditListener(auditService)

    @Test
    fun `submits sign content and location metadata to the outbox service`() = runTest {
        val player = mockPlayer()
        val location = Location(null, 2.0, 64.0, 3.0)
        val block = mock(Block::class.java)
        val event = mock(SignChangeEvent::class.java)
        whenever(event.lines()).thenReturn(listOf(Component.text("Welcome"), Component.text("Builders")))
        whenever(event.player).thenReturn(player)
        whenever(event.block).thenReturn(block)
        whenever(block.location).thenReturn(location)

        listener.onSignChange(event)

        verify(auditService).record(
            player.uniqueId,
            player.name,
            ContentType.sign,
            "Welcome\nBuilders",
            mapOf(
                "sign.lines[0]" to "Welcome",
                "sign.lines[1]" to "Builders",
            ),
            ItemContentAuditMetadata(
                x = 2.0,
                y = 64.0,
                z = 3.0,
            ),
        )
    }

    @Test
    fun `submits book pages title and author as separate text fields`() = runTest {
        val player = mockPlayer()
        val previous = mock(BookMeta::class.java)
        val current = mock(BookMeta::class.java)
        whenever(previous.pages()).thenReturn(listOf(Component.text("Private old page")))
        whenever(current.pages()).thenReturn(listOf(Component.text("Current page"), Component.text("Second page")))
        whenever(current.title).thenReturn("Field notes")
        whenever(current.author).thenReturn("Builder")
        val event = mock(PlayerEditBookEvent::class.java)
        whenever(event.previousBookMeta).thenReturn(previous)
        whenever(event.newBookMeta).thenReturn(current)
        whenever(event.player).thenReturn(player)

        listener.onBookChange(event)

        verify(auditService).record(
            player.uniqueId,
            player.name,
            ContentType.book,
            "Current page\nSecond page",
            mapOf(
                "book.pages[0]" to "Current page",
                "book.pages[1]" to "Second page",
                "book.title" to "Field notes",
                "book.author" to "Builder",
            ),
            ItemContentAuditMetadata(
                pageCount = 2,
                title = "Field notes",
                author = "Builder",
            ),
        )
    }

    @Test
    fun `submits item rename content and item metadata`() = runTest {
        val player = mockPlayer()
        val item = mock(ItemStack::class.java)
        whenever(item.type).thenReturn(Material.STONE)
        whenever(item.amount).thenReturn(3)

        listener.onItemRenamed(ItemRenamedEvent(Component.text("Stone stack"), item, player))

        verify(auditService).record(
            player.uniqueId,
            player.name,
            ContentType.item_rename,
            "Stone stack",
            mapOf("item.custom_name" to "Stone stack"),
            ItemContentAuditMetadata(
                itemType = "STONE",
                quantity = 3,
            ),
        )
    }

    @Test
    fun `ignores signs with no visible content`() = runTest {
        val player = mockPlayer()
        val block = mock(Block::class.java)
        val event = mock(SignChangeEvent::class.java)
        whenever(event.lines()).thenReturn(
            listOf(
                Component.empty(),
                Component.text("   "),
                Component.text("\n\t"),
                Component.text("\u200B\u2060\uFEFF"),
            ),
        )
        whenever(event.player).thenReturn(player)
        whenever(event.block).thenReturn(block)
        whenever(block.location).thenReturn(Location(null, 2.0, 64.0, 3.0))

        listener.onSignChange(event)

        verifyNoInteractions(auditService)
    }

    @Test
    fun `ignores unchanged books`() = runTest {
        val metadata = mock(BookMeta::class.java)
        val unchangedBook = mock(PlayerEditBookEvent::class.java)
        whenever(unchangedBook.previousBookMeta).thenReturn(metadata)
        whenever(unchangedBook.newBookMeta).thenReturn(metadata)
        listener.onBookChange(unchangedBook)

        verify(auditService, never()).record(any(), any(), any(), any(), any(), any())
    }

    @Test
    fun `only audits custom names taken from an anvil result`() = runTest {
        val player = mockPlayer()
        val inventory = mock(AnvilInventory::class.java)
        val item = mock(ItemStack::class.java)
        val itemMeta = mock(ItemMeta::class.java)
        val event = mock(InventoryClickEvent::class.java)
        whenever(event.whoClicked).thenReturn(player)
        whenever(event.inventory).thenReturn(inventory)
        whenever(event.rawSlot).thenReturn(2)
        whenever(event.currentItem).thenReturn(item)
        whenever(item.type).thenReturn(Material.STONE)
        whenever(item.amount).thenReturn(1)
        whenever(item.itemMeta).thenReturn(itemMeta)
        whenever(itemMeta.displayName()).thenReturn(Component.text("Named item"))

        listener.onInventoryClick(event)

        verify(auditService).record(
            player.uniqueId,
            player.name,
            ContentType.item_rename,
            "Named item",
            mapOf("item.custom_name" to "Named item"),
            ItemContentAuditMetadata(
                itemType = "STONE",
                quantity = 1,
            ),
        )

        val nonPlayerEvent = mock(InventoryClickEvent::class.java)
        whenever(nonPlayerEvent.whoClicked).thenReturn(mock(HumanEntity::class.java))
        listener.onInventoryClick(nonPlayerEvent)
        val wrongInventory = mock(InventoryClickEvent::class.java)
        whenever(wrongInventory.whoClicked).thenReturn(player)
        whenever(wrongInventory.inventory).thenReturn(mock(Inventory::class.java))
        listener.onInventoryClick(wrongInventory)
        verifyNoMoreInteractions(auditService)
    }

    private fun mockPlayer(): Player {
        return mock(Player::class.java).also {
            whenever(it.name).thenReturn("Player")
            whenever(it.uniqueId).thenReturn(UUID.fromString("652a2bc4-e8cd-405d-b7b6-98156ee2dc09"))
        }
    }
}
