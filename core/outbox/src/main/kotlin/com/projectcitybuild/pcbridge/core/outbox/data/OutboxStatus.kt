package com.projectcitybuild.pcbridge.core.outbox.data

enum class OutboxStatus {
    PENDING,
    IN_FLIGHT,
    DELIVERED,
    FAILED,
}
