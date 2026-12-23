package com.projectcitybuild.pcbridge.features.afk

import com.projectcitybuild.pcbridge.core.observability.tracing.TracerFactory

internal val afkTracer = TracerFactory.make("features.afk")
