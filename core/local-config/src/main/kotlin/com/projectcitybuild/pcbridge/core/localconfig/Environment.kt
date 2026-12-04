package com.projectcitybuild.pcbridge.core.localconfig

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class Environment(val rawValue: String) {
    @SerialName("dev")
    DEV("dev"),

    @SerialName("production")
    PRODUCTION("production"),

    @SerialName("e2e")
    E2E("e2e"),
    ;

    val isProduction: Boolean
        get() = this == PRODUCTION

    val isE2e: Boolean
        get() = this == E2E
}
