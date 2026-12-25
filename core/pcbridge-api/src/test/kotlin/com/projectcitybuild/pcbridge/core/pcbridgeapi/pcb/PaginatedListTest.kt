package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.PaginatedList
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PaginatedListTest {
    @Test
    fun `a partial last page counts towards the total pages`() {
        assertEquals(3, page(total = 5).totalPages)
        assertEquals(2, page(total = 4).totalPages)
    }

    private fun page(total: Int) = PaginatedList(
        data = listOf("gamma", "delta"),
        currentPage = 2,
        perPage = 2,
        to = 4,
        total = total,
    )
}
