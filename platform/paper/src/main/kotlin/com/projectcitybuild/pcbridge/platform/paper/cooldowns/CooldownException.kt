package com.projectcitybuild.pcbridge.platform.paper.cooldowns

import kotlin.time.Duration

class CooldownException(val remainingTime: Duration) : Exception()
