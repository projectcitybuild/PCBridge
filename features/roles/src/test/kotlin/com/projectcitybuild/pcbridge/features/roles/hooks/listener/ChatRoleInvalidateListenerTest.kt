package com.projectcitybuild.pcbridge.features.roles.hooks.listener

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionRoleData
import com.projectcitybuild.pcbridge.features.roles.domain.ChatRoleFormatter
import com.projectcitybuild.pcbridge.features.roles.domain.RolesFilter
import com.projectcitybuild.pcbridge.features.roles.domain.repositories.ChatRoleRepository
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSession
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSyncedState
import com.projectcitybuild.pcbridge.runtime.state.events.PlayerStateCreatedEvent
import com.projectcitybuild.pcbridge.runtime.state.events.PlayerStateUpdatedEvent
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import io.github.reactivecircus.cache4k.Cache
import kotlinx.coroutines.test.runTest
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextComponent
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.LocalDateTime
import java.util.UUID

class ChatRoleInvalidateListenerTest {
    private val playerUuid = UUID.randomUUID()
    private val session = SessionStore()
    private val repository = ChatRoleRepository(
        session = session,
        chatRoleFormatter = ChatRoleFormatter(RolesFilter()),
        roleCache = Cache.Builder<UUID, ChatRoleRepository.CachedComponent>().build(),
    )
    private val listener = ChatRoleInvalidateListener(repository)

    @Test
    fun `chat shows the new role after the roles of a player change`() = runTest {
        val previous = setSession("builder")
        assertEquals("builder", displayedRoles())

        val current = setSession("staff")
        listener.onPlayerStateUpdated(PlayerStateUpdatedEvent(previous, current, playerUuid))

        assertEquals("staff", displayedRoles())
    }

    @Test
    fun `chat does not show roles from a previous connection`() = runTest {
        setSession("builder")
        assertEquals("builder", displayedRoles())

        val current = setSession("staff")
        listener.onPlayerStateCreated(PlayerStateCreatedEvent(current, playerUuid))

        assertEquals("staff", displayedRoles())
    }

    private suspend fun setSession(roleName: String): PlayerSession {
        val role = MinecraftConnectionRoleData(
            id = roleName.hashCode(),
            name = roleName,
            minecraftName = null,
            minecraftHoverText = null,
            minecraftDisplayName = roleName,
            roleType = "build",
            displayPriority = 1,
        )
        val playerSession = PlayerSession(
            synced = PlayerSyncedState.Valid(roles = listOf(role)),
            connectedAt = LocalDateTime.MIN,
        )
        session.mutate { it.copy(players = mapOf(playerUuid to playerSession)) }
        return playerSession
    }

    private suspend fun displayedRoles() = repository.getRolesComponent(playerUuid).value?.plainText()

    private fun Component.plainText(): String = (this as? TextComponent)?.content().orEmpty() +
        children().joinToString("") { it.plainText() }
}
