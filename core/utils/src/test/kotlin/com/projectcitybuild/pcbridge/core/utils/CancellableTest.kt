package com.projectcitybuild.pcbridge.core.utils

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CancellableTest {
    @Test
    fun `runs its handler once no matter how many times it is cancelled`() {
        var cancelCount = 0
        val cancellable = Cancellable { cancelCount++ }
        assertFalse(cancellable.isCancelled)

        cancellable.cancel()
        cancellable.cancel()

        assertEquals(1, cancelCount)
        assertTrue(cancellable.isCancelled)
    }
}
