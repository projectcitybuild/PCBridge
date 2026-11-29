package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models

data class MinecraftPlayerNicknameChangeRequest(
    val uuid: String,
    val newNickname: String?,
)
