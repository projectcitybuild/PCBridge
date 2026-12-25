package com.projectcitybuild.pcbridge.integrations.luckperms

import com.projectcitybuild.pcbridge.core.observability.logging.logSync
import com.projectcitybuild.pcbridge.runtime.permissions.PermissionsProvider
import com.projectcitybuild.pcbridge.runtime.state.data.PurchasedPermission
import net.luckperms.api.LuckPerms
import net.luckperms.api.model.user.User
import net.luckperms.api.node.Node
import net.luckperms.api.node.NodeType
import net.luckperms.api.node.types.InheritanceNode
import java.time.Clock
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.stream.Collectors

class LuckPermsPermissionsProvider(
    private val luckPerms: LuckPerms,
    private val clock: Clock = Clock.systemUTC(),
) : PermissionsProvider {
    private val purchasedNodes = ConcurrentHashMap<UUID, List<Node>>()

    class PermissionUserNotFoundException() : Exception()

    override fun getUserRoles(playerUUID: UUID): Set<String> {
        val user = getUser(playerUUID)

        return user.nodes.stream()
            .filter(NodeType.INHERITANCE::matches)
            .map(NodeType.INHERITANCE::cast)
            .map { it.groupName }
            .collect(Collectors.toSet())
            .toSet()
    }

    override fun setUserRoles(
        playerUUID: UUID,
        roleNames: Set<String>,
    ) {
        val user = getUser(playerUUID)

        user.nodes.stream()
            .filter(NodeType.INHERITANCE::matches)
            .map(NodeType.INHERITANCE::cast)
            .collect(Collectors.toSet())
            .forEach { groupNode ->
                user.data().remove(groupNode)
            }

        roleNames.forEach { groupName ->
            val groupNode = InheritanceNode.builder(groupName).build()
            user.data().add(groupNode)
            logSync.debug { "Assigning to $groupName group" }
        }

        luckPerms.userManager.saveUser(user)
    }

    override fun setPurchasedPermissions(
        playerUUID: UUID,
        permissions: List<PurchasedPermission>,
    ) {
        if (permissions.isEmpty() && luckPerms.userManager.getUser(playerUUID) == null) {
            // LuckPerms unloaded the player, and the transient nodes with them.
            purchasedNodes.remove(playerUUID)
            return
        }
        val now = clock.instant()
        val nodes = permissions
            .filter { permission -> permission.expiresAt?.let { it > now } ?: true }
            .map { permission ->
                Node.builder(permission.node)
                    .apply { permission.expiresAt?.let(::expiry) }
                    .build()
            }

        // LuckPerms does not save transient nodes, and they are separate from
        // the nodes that staff set.
        val data = getUser(playerUUID).transientData()
        purchasedNodes.compute(playerUUID) { _, previous ->
            previous.orEmpty().forEach { data.remove(it) }
            // If another plugin already added the same node, this does not own it.
            nodes.filter { data.add(it).wasSuccessful() }.ifEmpty { null }
        }
    }

    private fun getUser(playerUUID: UUID): User {
        val user = luckPerms.userManager.getUser(playerUUID)
        if (user == null) {
            logSync.error { "Could not load user ($playerUUID) from permissions manager" }
            throw PermissionUserNotFoundException()
        }
        return user
    }
}
