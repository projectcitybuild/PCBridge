package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models

import kotlin.math.ceil

data class PaginatedList<T>(
    val data: List<T>,
    val currentPage: Int,
    val perPage: Int,
    val to: Int?,
    val total: Int,
) {
    val totalPages: Int
        get() = ceil(total.toDouble() / perPage.toDouble()).toInt()

    fun <R> map(transform: (T) -> R) = PaginatedList(
        data = data.map(transform),
        currentPage = currentPage,
        perPage = perPage,
        to = to,
        total = total,
    )
}
