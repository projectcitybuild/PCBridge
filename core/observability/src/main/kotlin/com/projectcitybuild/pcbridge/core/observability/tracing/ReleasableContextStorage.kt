package com.projectcitybuild.pcbridge.core.observability.tracing

import io.opentelemetry.context.Context
import io.opentelemetry.context.ContextStorage
import io.opentelemetry.context.Scope
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.atomic.AtomicReference

/**
 * Keeps the current tracing context of each thread, and can release the contexts
 * of all threads.
 *
 * Sentry sets a context on each thread that uses it, and does not remove it. The
 * server thread and the shared coroutine threads continue after a hot reload,
 * thus the default storage keeps the old engine in memory.
 *
 * A thread has only a reference that is a JDK type. [close] clears it from a
 * different thread.
 */
internal class ReleasableContextStorage :
    ContextStorage,
    AutoCloseable {
    private val threadReference = ThreadLocal<AtomicReference<Context?>>()

    // Weak, thus a thread that ends does not leave its reference here.
    private val references: MutableSet<AtomicReference<Context?>> =
        Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap()))

    @Volatile
    private var closed = false

    override fun current(): Context? = threadReference.get()?.get()

    override fun attach(toAttach: Context?): Scope {
        val previous = current()
        if (toAttach == null || toAttach === previous || closed) return Scope.noop()

        set(toAttach)
        return AttachedScope(previous, toAttach)
    }

    override fun close() {
        closed = true
        synchronized(references) { references.forEach { it.set(null) } }
    }

    private fun set(context: Context?) {
        val reference = threadReference.get()
            ?: AtomicReference<Context?>().also {
                threadReference.set(it)
                references.add(it)
            }
        reference.set(context)
        // close() can run at the same time on a different thread.
        if (closed) reference.set(null)
    }

    private inner class AttachedScope(
        private val previous: Context?,
        private val attached: Context,
    ) : Scope {
        private var isClosed = false

        override fun close() {
            // As in the default storage, ignore a scope that is not the current
            // scope of this thread.
            if (isClosed || current() !== attached) return
            isClosed = true
            set(previous)
        }
    }
}
