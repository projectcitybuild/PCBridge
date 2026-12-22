package com.projectcitybuild.pcbridge.features.gameplay.hooks.arguments

import com.mojang.brigadier.arguments.ArgumentType
import com.mojang.brigadier.context.CommandContext
import com.mojang.brigadier.suggestion.SuggestionsBuilder
import org.bukkit.Server
import org.bukkit.World
import org.bukkit.entity.Player
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

/**
 * Time and target share one greedy argument, so accepting a suggestion must only replace the token at the cursor.
 */
class TimeInputSuggestionsTest {
    private val nether = mock<World>().also { whenever(it.name).thenReturn("nether") }
    private val alex = mock<Player>().also { whenever(it.name).thenReturn("Alex") }
    private val steve = mock<Player>().also { whenever(it.name).thenReturn("Steve") }
    private val server = mock<Server>().also {
        whenever(it.worlds).thenReturn(listOf(nether))
        whenever(it.onlinePlayers).thenReturn(listOf(alex, steve))
    }

    @Test
    fun `world time suggests times and then worlds`() {
        val argument = WorldTimeCommandInputArgumentParser(server)

        assertEquals(listOf("noon"), completions(argument, "NO"))
        assertTrue(completions(argument, "noon ").containsAll(listOf("noon @all", "noon nether")))
    }

    @Test
    fun `player time suggests times and then matching players`() {
        val argument = PlayerTimeCommandInputArgumentParser(server)

        assertEquals(listOf("noon"), completions(argument, "NO"))
        assertEquals(listOf("noon Alex"), completions(argument, "noon al"))
    }

    private fun completions(
        argument: ArgumentType<*>,
        input: String,
    ): List<String> = argument
        .listSuggestions(mock<CommandContext<Any>>(), SuggestionsBuilder(input, 0))
        .get()
        .list
        .map { it.apply(input) }
}
