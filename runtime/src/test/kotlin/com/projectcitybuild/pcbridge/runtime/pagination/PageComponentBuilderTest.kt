package com.projectcitybuild.pcbridge.runtime.pagination

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.PaginatedList
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PageComponentBuilderTest {
    @Test
    fun `a middle page links to each item and to the pages before and after it`() {
        val component = buildPage(pageNumber = 2, totalPages = 3)

        assertEquals(
            listOf("/warp alpha", "/warp beta", "/warps list 1", "/warps list 3"),
            component.clickCommands(),
        )
        val text = PlainTextComponentSerializer.plainText().serialize(component)
        assertTrue(text.contains("2/3"), text)
        assertTrue(text.contains("alpha"), text)
        assertTrue(text.contains("beta"), text)
    }

    @Test
    fun `navigation never links outside the available pages`() {
        val itemCommands = listOf("/warp alpha", "/warp beta")

        assertEquals(itemCommands + "/warps list 2", buildPage(pageNumber = 1, totalPages = 3).clickCommands())
        assertEquals(itemCommands + "/warps list 2", buildPage(pageNumber = 3, totalPages = 3).clickCommands())
        assertEquals(itemCommands, buildPage(pageNumber = 1, totalPages = 1).clickCommands())
    }

    @Test
    fun `a partial last page counts towards the total pages`() {
        val component = PageComponentBuilder().buildWithComponents(
            title = "Items",
            paginated = PaginatedList(data = listOf("gamma", "delta"), currentPage = 2, perPage = 2, to = 4, total = 5),
            pageCommand = { "/items $it" },
            itemDecorator = { Component.text(it) },
        )

        assertEquals(listOf("/items 1", "/items 3"), component.clickCommands())
    }

    private fun buildPage(
        pageNumber: Int,
        totalPages: Int,
    ) = PageComponentBuilder().buildWithComponents(
        title = "Warps",
        items = listOf("alpha", "beta"),
        pageNumber = pageNumber,
        totalPages = totalPages,
        pageCommand = { "/warps list $it" },
        itemClickCommand = { "/warp $it" },
        itemDecorator = { Component.text(it) },
    )

    private fun Component.clickCommands(): List<String> {
        val own = (clickEvent()?.payload() as? ClickEvent.Payload.Text)?.value()
        return listOfNotNull(own) + children().flatMap { it.clickCommands() }
    }
}
