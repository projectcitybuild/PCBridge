package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models

data class PaginatedList<T>(
    val data: List<T>,
    val currentPage: Int,
    val perPage: Int,
    val to: Int?,
    val total: Int,
)
