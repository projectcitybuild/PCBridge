package com.projectcitybuild.pcbridge.runtime.connection

import com.projectcitybuild.pcbridge.runtime.connection.middleware.ConnectionResult
import java.net.InetAddress
import java.util.UUID

interface ConnectionPreAuthorizationCheck {
    suspend fun check(
        uuid: UUID,
        ip: InetAddress,
    ): ConnectionResult?
}
