package com.projectcitybuild.pcbridge.features.perks

import com.projectcitybuild.pcbridge.features.perks.hooks.listeners.PurchasedPermissionsListener
import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownReason
import com.projectcitybuild.pcbridge.runtime.permissions.Permissions
import com.projectcitybuild.pcbridge.runtime.permissions.PermissionsProvider
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSession
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSyncedState
import com.projectcitybuild.pcbridge.runtime.state.data.PurchasedPermission
import com.projectcitybuild.pcbridge.runtime.state.events.PlayerStateCreatedEvent
import com.projectcitybuild.pcbridge.runtime.state.events.PlayerStateUpdatedEvent
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID

class PurchasedPermissionsTest {
    private val provider = mock<PermissionsProvider>()
    private val permissions = Permissions().apply { setProvider(this@PurchasedPermissionsTest.provider) }
    private val listener = PurchasedPermissionsListener(permissions)
    private val player = UUID.randomUUID()
    private val nightVision = PurchasedPermission("pcbridge.build.nightvision", Instant.parse("2026-06-10T12:00:00Z"))

    private fun sessionWith(vararg purchased: PurchasedPermission) =
        PlayerSession(PlayerSyncedState.Valid(purchasedPermissions = purchased.toList()), LocalDateTime.MIN)

    @Test
    fun `a player gets only single permissions, not wildcards or groups`() {
        val unsafe = listOf("*", "pcbridge.*", "group.admin", "Group.admin", "regex=.*", "r=pcbridge\\.(.*)", "pcbridge.{a,b}")

        listener.onPlayerStateCreated(
            PlayerStateCreatedEvent(
                sessionWith(nightVision, *unsafe.map { PurchasedPermission(it) }.toTypedArray()),
                player,
            ),
        )

        verify(provider).setPurchasedPermissions(player, listOf(nightVision))
    }

    @Test
    fun `a refund removes the permission`() {
        listener.onPlayerStateUpdated(PlayerStateUpdatedEvent(sessionWith(nightVision), sessionWith(), player))

        verify(provider).setPurchasedPermissions(player, emptyList())
    }

    @Test
    fun `a change of other data does not set the permissions again`() {
        listener.onPlayerStateUpdated(
            PlayerStateUpdatedEvent(sessionWith(nightVision), sessionWith(nightVision).copy(entityId = 1), player),
        )

        verify(provider, never()).setPurchasedPermissions(any(), any())
    }

    @Test
    fun `a hot reload removes the permissions, because the next engine sets them again`() = runTest {
        val session = SessionStore()
        session.mutate { it.copy(players = mapOf(player to sessionWith(nightVision), UUID.randomUUID() to sessionWith())) }
        val shutdown = PurchasedPermissionsShutdown(session, permissions)

        shutdown.onShutdown(ShutdownReason.SERVER_STOP)
        verifyNoInteractions(provider)

        shutdown.onShutdown(ShutdownReason.ENGINE_SWAP)
        verify(provider).setPurchasedPermissions(player, emptyList())
    }
}
