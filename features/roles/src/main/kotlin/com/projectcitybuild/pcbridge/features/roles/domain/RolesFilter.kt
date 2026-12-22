package com.projectcitybuild.pcbridge.features.roles.domain

import com.projectcitybuild.pcbridge.core.observability.logging.logSync
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionRoleData
import com.projectcitybuild.pcbridge.features.roles.domain.data.RoleType

class RolesFilter {
    /**
     * Sorts the given collection of roles into a Map, where only
     * the highest display priority of a RoleType is present
     */
    fun filter(roles: Set<MinecraftConnectionRoleData>): Map<RoleType, MinecraftConnectionRoleData> {
        if (roles.isEmpty()) {
            return emptyMap()
        }
        val mapping = mutableMapOf<RoleType, MinecraftConnectionRoleData>()
        for (role in roles) {
            val rawRoleType = role.roleType
            val displayPriority = role.displayPriority

            if (rawRoleType == null || displayPriority == null) continue

            val roleType = runCatching { RoleType.valueOf(rawRoleType.uppercase()) }.getOrNull()
            if (roleType == null) {
                logSync.error { "$rawRoleType is not a recognized role type" }
                continue
            }
            val existing = mapping[roleType]
            if (existing == null || existing.displayPriority!! < displayPriority) {
                mapping[roleType] = role
            }
        }
        return mapping
    }
}