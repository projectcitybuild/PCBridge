package com.projectcitybuild.pcbridge.shared.cooldowns

import kotlin.time.Duration

class CooldownException(val remainingTime: Duration) : Exception()
