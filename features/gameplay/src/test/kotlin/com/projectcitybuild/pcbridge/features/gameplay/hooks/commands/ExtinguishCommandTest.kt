package com.projectcitybuild.pcbridge.features.gameplay.hooks.commands

import com.projectcitybuild.pcbridge.core.l10n.l10n
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.mockito.Mockito.verify
import org.mockito.kotlin.whenever

class ExtinguishCommandTest {
    @Test
    fun `extinguishes a target who is on fire`() = runTest {
        val harness = GameplayCommandTestHarness(this)
        whenever(harness.target.fireTicks).thenReturn(20)

        harness.execute(ExtinguishCommand(harness.plugin, harness.server, harness.executor), "extinguish Alex")

        verify(harness.target).fireTicks = 0
        verify(harness.sender).sendMessage(l10n.gameplay.playerExtinguished("Alex"))
    }

    @Test
    fun `reports when the target is not on fire`() = runTest {
        val harness = GameplayCommandTestHarness(this)
        whenever(harness.target.fireTicks).thenReturn(0)

        harness.execute(ExtinguishCommand(harness.plugin, harness.server, harness.executor), "extinguish Alex")

        verify(harness.sender).sendMessage(l10n.gameplay.playerNotOnFire("Alex"))
    }
}
