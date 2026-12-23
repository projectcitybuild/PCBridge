package com.projectcitybuild.pcbridge.platform.webserver

import com.projectcitybuild.pcbridge.platform.webserver.data.WebhookEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update

fun interface WebhookDelegate {
    suspend fun handle(event: WebhookEvent)
}

class WebhookIngress(
    private val delegate: WebhookDelegate,
) : WebhookDelegate {
    @Volatile
    private var ready = false
    private val eventsInProgress = MutableStateFlow(0)

    val isReady: Boolean
        get() = ready

    fun markReady() {
        ready = true
    }

    fun quiesce() {
        ready = false
    }

    override suspend fun handle(event: WebhookEvent) {
        // Count the event before the check. Then awaitIdle() cannot miss an
        // event that was accepted.
        eventsInProgress.update { it + 1 }
        try {
            check(ready) { "Webhook ingress is not ready" }
            delegate.handle(event)
        } finally {
            eventsInProgress.update { it - 1 }
        }
    }

    /**
     * Waits until no event is in progress. Call [quiesce] first.
     */
    suspend fun awaitIdle() {
        eventsInProgress.first { it == 0 }
    }
}
