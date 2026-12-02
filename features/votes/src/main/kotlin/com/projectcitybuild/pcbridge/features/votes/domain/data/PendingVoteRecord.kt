package com.projectcitybuild.pcbridge.features.votes.domain.data

internal data class PendingVoteRecord(
    val eventId: String,
    val vote: Vote,
    val attempts: Int = 0,
    val nextAttemptAtMillis: Long = 0,
    val status: PendingVoteStatus = PendingVoteStatus.PENDING,
    val failure: String? = null,
)
