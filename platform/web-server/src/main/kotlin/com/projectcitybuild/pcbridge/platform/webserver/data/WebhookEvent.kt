package com.projectcitybuild.pcbridge.platform.webserver.data

/**
 * The content of a webhook. Each feature defines the events of its webhooks.
 *
 * The events are logged. If an event contains much data, or data that must not
 * be in the logs, override [toString].
 */
interface WebhookEvent
