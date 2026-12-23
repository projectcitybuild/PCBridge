package com.projectcitybuild.pcbridge.core.observability.tracing

import io.opentelemetry.context.Context
import io.opentelemetry.context.ContextKey
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test
import java.util.concurrent.Callable
import java.util.concurrent.Executors

class ReleasableContextStorageTest {
    private val storage = ReleasableContextStorage()
    private val outer = context("outer")
    private val inner = context("inner")

    private fun context(name: String) = Context.root().with(ContextKey.named<String>("name"), name)

    @Test
    fun `the previous context continues after a scope closes`() {
        storage.attach(outer).use {
            storage.attach(inner).use { assertSame(inner, storage.current()) }
            assertSame(outer, storage.current())
        }
        assertNull(storage.current())
    }

    @Test
    fun `a scope that closes too early does not remove the context of a later scope`() {
        val early = storage.attach(outer)
        storage.attach(inner)

        early.close()

        assertSame(inner, storage.current())
    }

    /**
     * The server thread and the coroutine threads continue after a hot reload. A
     * context that stays there keeps the old engine in memory.
     */
    @Test
    fun `close releases the contexts of all threads`() {
        Executors.newSingleThreadExecutor().use { otherThread ->
            storage.attach(outer)
            otherThread.submit { storage.attach(outer) }.get()

            storage.close()

            assertNull(storage.current())
            assertNull(otherThread.submit(Callable { storage.current() }).get())
        }
    }

    @Test
    fun `a scope that closes after the storage does not set a context`() {
        storage.attach(outer)
        val scope = storage.attach(inner)
        storage.close()

        scope.close()
        storage.attach(outer)

        assertNull(storage.current())
    }
}
