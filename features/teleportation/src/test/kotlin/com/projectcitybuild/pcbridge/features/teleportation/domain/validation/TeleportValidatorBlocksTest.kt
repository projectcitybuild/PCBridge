package com.projectcitybuild.pcbridge.features.teleportation.domain.validation

import com.projectcitybuild.pcbridge.core.validation.ValidationResult
import com.projectcitybuild.pcbridge.features.teleportation.domain.data.TeleportFlags
import com.projectcitybuild.pcbridge.runtime.social.PlayerBlocks
import org.bukkit.entity.Player
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.util.UUID

class TeleportValidatorBlocksTest {
    private val requester = onlinePlayer()
    private val target = onlinePlayer()
    private val playerBlocks = mock<PlayerBlocks>()
    private val validator = TeleportValidator(playerBlocks)

    private fun onlinePlayer(): Player {
        val uuid = UUID.randomUUID()
        return mock {
            on { uniqueId } doReturn uuid
            on { isOnline } doReturn true
            on { hasPermission(any<String>()) } doReturn true
        }
    }

    private fun ValidationResult<*>.errors() = (this as? ValidationResult.Invalid)?.errors ?: emptyList()

    @Test
    fun `rejects teleport requests between blocked players`() {
        whenever(playerBlocks.isBlockedBetween(requester.uniqueId, target.uniqueId)).thenReturn(true)

        assertEquals(listOf(TeleportValidationError.Blocked), validator.to(requester, target).errors())
        assertEquals(listOf(TeleportValidationError.Blocked), validator.requestHere(requester, target).errors())
    }

    @Test
    fun `allows teleport requests between players who have not blocked each other`() {
        whenever(playerBlocks.isBlockedBetween(requester.uniqueId, target.uniqueId)).thenReturn(false)

        assertTrue(validator.to(requester, target) is ValidationResult.Valid)
        assertTrue(validator.requestHere(requester, target) is ValidationResult.Valid)
    }

    @Test
    fun `forced teleports by staff ignore blocks`() {
        whenever(playerBlocks.isBlockedBetween(requester.uniqueId, target.uniqueId)).thenReturn(true)

        assertTrue(validator.to(requester, target, TeleportFlags(force = true)) is ValidationResult.Valid)
    }
}
