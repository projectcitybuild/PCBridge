package com.projectcitybuild.pcbridge.features.gameplay.hooks.commands

import com.mojang.brigadier.exceptions.CommandSyntaxException
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.PlayerHttpService
import com.projectcitybuild.pcbridge.core.permissions.PermissionNode
import com.projectcitybuild.pcbridge.features.gameplay.GameplayPermissions
import com.projectcitybuild.pcbridge.features.gameplay.domain.data.SpeedType
import com.projectcitybuild.pcbridge.features.gameplay.domain.services.PlayerSpeedService
import com.projectcitybuild.pcbridge.platform.paper.commands.BrigadierCommand
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.Mockito.mock
import org.mockito.kotlin.any
import org.mockito.kotlin.whenever

class GameplayCommandPermissionsTest {
    @Test
    fun `each command is refused without its own permission`() = runTest {
        val harness = GameplayCommandTestHarness(this)
        with(harness) {
            assertRequires(GameplayPermissions.BURN, BurnCommand(plugin, server, executor), "burn Alex")
            assertRequires(GameplayPermissions.DIE, DieCommand(plugin, executor), "die")
            assertRequires(GameplayPermissions.EXTINGUISH, ExtinguishCommand(plugin, server, executor), "extinguish Alex")
            assertRequires(GameplayPermissions.FEED, FeedCommand(plugin, server, executor), "feed Alex")
            val speedService = PlayerSpeedService(mock(PlayerHttpService::class.java))
            assertRequires(
                GameplayPermissions.FLY_SPEED,
                SpeedCommand(SpeedType.FLY, plugin, server, speedService, executor),
                "flyspeed 2",
            )
            assertRequires(
                GameplayPermissions.FLY_SPEED_OTHERS,
                SpeedCommand(SpeedType.FLY, plugin, server, speedService, executor),
                "flyspeed 2 Alex",
            )
            assertRequires(
                GameplayPermissions.WALK_SPEED,
                SpeedCommand(SpeedType.WALK, plugin, server, speedService, executor),
                "walkspeed 2",
            )
            assertRequires(
                GameplayPermissions.WALK_SPEED_OTHERS,
                SpeedCommand(SpeedType.WALK, plugin, server, speedService, executor),
                "walkspeed 2 Alex",
            )
            assertRequires(GameplayPermissions.GAMEMODE, GameModeCommand(plugin, server, executor), "gamemode creative")
            assertRequires(GameplayPermissions.GOD, GodCommand(plugin, server, executor), "god")
            assertRequires(GameplayPermissions.GOD_OTHERS, GodCommand(plugin, server, executor), "god Alex")
            assertRequires(GameplayPermissions.HEAL, HealCommand(plugin, server, executor), "heal Alex")
            assertRequires(GameplayPermissions.ICE, IceCommand(plugin, server, executor), "ice Alex")
            assertRequires(GameplayPermissions.KILL, KillCommand(plugin, server, executor), "kill Alex")
            assertRequires(GameplayPermissions.PURGE, PurgeCommand(plugin, server, executor), "purge Alex")
            assertRequires(GameplayPermissions.XP, XpCommand(plugin, server, executor), "xp set 20")
            assertRequires(GameplayPermissions.TIME, TimeCommand(server, worldTimeService, executor), "time noon")
            assertRequires(GameplayPermissions.WEATHER, WeatherCommand(plugin, worldWeatherService, executor), "weather clear")
            assertRequires(
                GameplayPermissions.PLAYER_TIME,
                PlayerTimeCommand(plugin, server, playerTimeService, executor),
                "ptime noon Alex",
            )
            assertRequires(
                GameplayPermissions.PLAYER_WEATHER,
                PlayerWeatherCommand(plugin, server, playerWeatherService, executor),
                "pweather sun Alex",
            )
        }
    }

    /** The sender has every other permission, so a command that checks the wrong node also fails. */
    private suspend fun GameplayCommandTestHarness.assertRequires(
        permission: PermissionNode,
        command: BrigadierCommand,
        input: String,
    ) {
        whenever(sender.hasPermission(any<String>())).thenAnswer { it.getArgument<String>(0) != permission.node }

        assertThrows<CommandSyntaxException>("'$input' must require ${permission.node}") {
            execute(command, input)
        }
    }
}
