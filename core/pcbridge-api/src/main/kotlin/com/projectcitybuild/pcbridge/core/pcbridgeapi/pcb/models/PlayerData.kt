package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models

import com.google.gson.annotations.SerializedName
import kotlinx.serialization.Serializable

@Serializable
data class PlayerData(
    @SerializedName("account")
    val account: Account? = null,

    @SerializedName("player")
    val player: Player? = null,

    @SerializedName("roles")
    val roles: List<Role> = emptyList(),

    @SerializedName("badges")
    val badges: List<Badge> = emptyList(),

    @SerializedName("elevation")
    val elevation: HttpOpElevation? = null,
    @SerializedName("social")
    val social: SocialData = SocialData(),
) {
    val isStaff: Boolean
        get() = roles.firstOrNull { it.roleType?.lowercase() == "staff" } != null
}
