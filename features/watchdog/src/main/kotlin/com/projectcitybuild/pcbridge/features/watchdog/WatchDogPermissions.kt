package com.projectcitybuild.pcbridge.features.watchdog

import com.projectcitybuild.pcbridge.core.permissions.PermissionNode

object WatchDogPermissions {
    // Receives a message in chat when an alert is fired
    val CHAT_ALERTS = PermissionNode("pcbridge.watchdog.chat_alerts")
}
