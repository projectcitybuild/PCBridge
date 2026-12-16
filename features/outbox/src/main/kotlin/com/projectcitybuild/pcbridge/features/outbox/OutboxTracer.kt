package com.projectcitybuild.pcbridge.features.outbox

import com.projectcitybuild.pcbridge.core.observability.tracing.TracerFactory

val outboxTracer = TracerFactory.make("features.outbox")
