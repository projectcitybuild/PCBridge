package com.projectcitybuild.pcbridge.core.localconfig

import com.google.gson.annotations.SerializedName
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Gson reads the config file, and it does not use [SerialName]. The alternate
 * names keep config files valid that contain the name of the constant.
 */
@Serializable
enum class Environment(val rawValue: String) {
    @SerialName("dev")
    @SerializedName(value = "dev", alternate = ["DEV"])
    DEV("dev"),

    @SerialName("production")
    @SerializedName(value = "production", alternate = ["PRODUCTION"])
    PRODUCTION("production"),

    @SerialName("e2e")
    @SerializedName(value = "e2e", alternate = ["E2E"])
    E2E("e2e"),
    ;

    val isProduction: Boolean
        get() = this == PRODUCTION

    val isE2e: Boolean
        get() = this == E2E
}
