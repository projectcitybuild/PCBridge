package com.projectcitybuild.pcbridge.core.pcbridgeapi

import okhttp3.OkHttpClient

/**
 * Stops the threads and closes the idle connections of this client, and of all
 * clients that [OkHttpClient.newBuilder] made from it. The client refuses
 * asynchronous calls after this.
 *
 * Requests that are in progress complete.
 */
internal fun OkHttpClient.releaseResources() {
    dispatcher.executorService.shutdown()
    connectionPool.evictAll()
}
