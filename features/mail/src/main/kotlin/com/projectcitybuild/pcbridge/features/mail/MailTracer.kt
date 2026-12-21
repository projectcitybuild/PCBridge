package com.projectcitybuild.pcbridge.features.mail

import com.projectcitybuild.pcbridge.core.observability.tracing.TracerFactory

val mailTracer = TracerFactory.make("features.mail")
