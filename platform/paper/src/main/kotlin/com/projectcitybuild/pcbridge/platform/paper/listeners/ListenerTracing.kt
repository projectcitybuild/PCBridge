package com.projectcitybuild.pcbridge.platform.paper.listeners

import com.projectcitybuild.pcbridge.core.observability.tracing.Tracer
import com.projectcitybuild.pcbridge.platform.paper.coroutines.WorkInProgress
import io.opentelemetry.api.common.Attributes
import io.opentelemetry.api.trace.SpanKind
import org.bukkit.event.Event
import org.bukkit.event.Listener

/**
 * Runs the work of a suspending listener. A hot reload waits a short time for
 * this work.
 */
suspend fun <T : Listener> Event.traced(
    tracer: Tracer,
    listener: Class<T>,
    block: suspend () -> Unit,
) {
    val attributes =
        Attributes.builder()
            .put("event", eventName)

    WorkInProgress.track {
        tracer.trace(
            operation = "listener.${listener.simpleName}",
            spanKind = SpanKind.SERVER,
            attributes = attributes.build(),
        ) {
            block()
        }
    }
}

fun <T : Listener> Event.tracedSync(
    tracer: Tracer,
    listener: Class<T>,
    block: () -> Unit,
) {
    val attributes =
        Attributes.builder()
            .put("event", eventName)

    tracer.traceSync(
        operation = "listener.${listener.simpleName}",
        spanKind = SpanKind.SERVER,
        attributes = attributes.build(),
    ) {
        block()
    }
}
