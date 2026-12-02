package com.projectcitybuild.pcbridge.core.outbox.contracts

class PersistenceFailure(
    message: String,
    cause: Throwable? = null,
) : RuntimeException(message, cause)
