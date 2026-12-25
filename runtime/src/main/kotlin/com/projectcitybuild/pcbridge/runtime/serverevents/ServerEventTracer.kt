package com.projectcitybuild.pcbridge.runtime.serverevents

import com.projectcitybuild.pcbridge.core.observability.tracing.TracerFactory

val serverEventTracer = TracerFactory.make("server_events")
