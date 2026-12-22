package com.projectcitybuild.pcbridge.features.bans.domain

import com.projectcitybuild.pcbridge.core.testsupport.apiIpBan
import com.projectcitybuild.pcbridge.core.testsupport.apiPlayerBan
import kotlin.random.Random

class Stubs private constructor() {
    companion object {
        fun playerBan() = apiPlayerBan(id = Random.Default.nextInt())

        fun ipBan() = apiIpBan(id = Random.Default.nextInt())
    }
}
