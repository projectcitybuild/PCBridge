package com.projectcitybuild.pcbridge.features.audit.listeners

import com.google.gson.JsonObject
import com.projectcitybuild.pcbridge.features.audit.domain.services.ItemTextAuditService
import com.projectcitybuild.pcbridge.features.building.domain.data.ItemRenamedEvent
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.SignChangeEvent
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.player.PlayerEditBookEvent
import org.bukkit.inventory.AnvilInventory

class ItemTextAuditListener(
    private val auditService: ItemTextAuditService,
) : Listener {
    @EventHandler(
        priority = EventPriority.MONITOR,
        ignoreCancelled = true,
    )
    suspend fun onSignChange(event: SignChangeEvent) {
        val lines = event.lines().map(PlainTextComponentSerializer.plainText()::serialize)

        val hasContent = lines.any(::hasVisibleContent)
        if (!hasContent) return

        val content = lines.joinToString(separator = "\n")

        val location = event.block.location
        val metadata = JsonObject().apply {
            location.world?.let { addProperty("world_uuid", it.uid.toString()) }
            addProperty("x", location.x)
            addProperty("y", location.y)
            addProperty("z", location.z)
        }
        auditService.record(
            playerUUID = event.player.uniqueId,
            playerName = event.player.name,
            contentType = "sign",
            content = content,
            textFields = lines
                .mapIndexed { index, line ->
                    "sign.lines[$index]" to line
                }.toMap(),
            metadata = metadata,
        )
    }

    @EventHandler(
        priority = EventPriority.MONITOR,
        ignoreCancelled = true,
    )
    suspend fun onBookChange(event: PlayerEditBookEvent) {
        val previous = event.previousBookMeta
        val current = event.newBookMeta
        if (previous == current) return

        val serializer = PlainTextComponentSerializer.plainText()
        val pages = current.pages().map(serializer::serialize)
        val metadata = JsonObject().apply {
            addProperty("page_count", pages.size)
            current.title?.let { addProperty("title", it) }
            current.author?.let { addProperty("author", it) }
        }
        auditService.record(
            playerUUID = event.player.uniqueId,
            playerName = event.player.name,
            contentType = "book",
            content = pages.joinToString(separator = "\n"),
            textFields = buildMap {
                pages.forEachIndexed { index, page -> put("book.pages[$index]", page) }
                current.title?.let { put("book.title", it) }
                current.author?.let { put("book.author", it) }
            },
            metadata = metadata,
        )
    }

    @EventHandler(
        priority = EventPriority.HIGHEST,
        ignoreCancelled = true,
    )
    suspend fun onInventoryClick(event: InventoryClickEvent) {
        val sender = event.whoClicked
        if (sender !is Player || event.inventory !is AnvilInventory) return
        if (event.rawSlot != 2) return

        val item = event.currentItem ?: return
        val displayName = item.itemMeta?.displayName() ?: return
        onItemRenamed(ItemRenamedEvent(displayName, item, sender))
    }

    @EventHandler(
        priority = EventPriority.MONITOR,
        ignoreCancelled = true,
    )
    suspend fun onItemRenamed(event: ItemRenamedEvent) {
        val metadata = JsonObject().apply {
            addProperty("item_type", event.item.type.name)
            addProperty("quantity", event.item.amount)
        }
        auditService.record(
            playerUUID = event.player.uniqueId,
            playerName = event.player.name,
            contentType = "item_rename",
            content = PlainTextComponentSerializer.plainText().serialize(event.displayName),
            textFields = mapOf(
                "item.custom_name" to PlainTextComponentSerializer.plainText().serialize(event.displayName),
            ),
            metadata = metadata,
        )
    }

    private fun hasVisibleContent(text: String): Boolean = text.any { char ->
        !char.isWhitespace() &&
            !char.isISOControl() &&
            char.category != CharCategory.FORMAT
    }
}
