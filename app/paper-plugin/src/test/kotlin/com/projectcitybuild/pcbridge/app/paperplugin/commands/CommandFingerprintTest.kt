package com.projectcitybuild.pcbridge.app.paperplugin.commands

import com.mojang.brigadier.Command
import com.mojang.brigadier.arguments.IntegerArgumentType
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.suggestion.SuggestionProvider
import com.projectcitybuild.pcbridge.app.engineapi.EngineCommand
import io.papermc.paper.command.brigadier.CommandSourceStack
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CommandFingerprintTest {
    private fun warp(
        argumentType: com.mojang.brigadier.arguments.ArgumentType<*> = StringArgumentType.word(),
        description: String = "Teleports to a warp",
        withSuggestions: Boolean = false,
        requirement: (CommandSourceStack) -> Boolean = { true },
        extraSubcommand: Boolean = false,
    ): EngineCommand {
        val argument = argument("name", argumentType).executes { Command.SINGLE_SUCCESS }
        if (withSuggestions) {
            argument.suggests(SuggestionProvider { _, builder -> builder.buildFuture() })
        }
        val root = literal("warp")
            .requires(requirement)
            .then(argument)
        if (extraSubcommand) {
            root.then(literal("list").executes { Command.SINGLE_SUCCESS })
        }
        return root.toEngineCommand(description)
    }

    private fun diff(
        before: EngineCommand,
        after: EngineCommand,
    ) = CommandFingerprint.of(listOf(before)).diff(CommandFingerprint.of(listOf(after)))

    @Test
    fun `same tree has an empty diff`() {
        assertTrue(diff(warp(), warp()).isEmpty)
    }

    @Test
    fun `different code in commands and requirements has an empty diff`() {
        val before = warp(requirement = { true })
        val after = warp(requirement = { false })

        assertTrue(diff(before, after).isEmpty)
    }

    @Test
    fun `added subcommand is in the diff`() {
        val result = diff(warp(), warp(extraSubcommand = true))

        assertEquals(listOf("/warp list [executes]"), result.added)
        assertTrue(result.removed.isEmpty())
    }

    @Test
    fun `changed argument type is in the diff`() {
        val result = diff(warp(), warp(argumentType = StringArgumentType.greedyString()))

        assertEquals(listOf("/warp <name: string(greedy_phrase)> [executes]"), result.added)
        assertEquals(listOf("/warp <name: string(single_word)> [executes]"), result.removed)
    }

    @Test
    fun `changed argument bounds are in the diff`() {
        val result = diff(
            warp(argumentType = IntegerArgumentType.integer(0, 10)),
            warp(argumentType = IntegerArgumentType.integer(0, 20)),
        )

        assertFalse(result.isEmpty)
    }

    @Test
    fun `custom argument type is described by its native type`() {
        val fingerprint = CommandFingerprint.of(listOf(warp(argumentType = PrefixArgumentType("x"))))

        assertTrue(fingerprint.entries.contains("/warp <name: custom string(single_word)> [executes]"))
    }

    @Test
    fun `different custom argument class with the same native type has an empty diff`() {
        assertTrue(diff(warp(argumentType = PrefixArgumentType("x")), warp(argumentType = PlainArgumentType())).isEmpty)
    }

    @Test
    fun `added suggestions are in the diff`() {
        assertFalse(diff(warp(), warp(withSuggestions = true)).isEmpty)
    }

    @Test
    fun `changed description is in the diff`() {
        assertFalse(diff(warp(), warp(description = "Goes to a warp")).isEmpty)
    }

    @Test
    fun `removed root command is in the diff`() {
        val home = literal("home").executes { Command.SINGLE_SUCCESS }.toEngineCommand()

        val result = CommandFingerprint.of(listOf(warp(), home)).diff(CommandFingerprint.of(listOf(warp())))

        assertEquals(listOf("/home [executes]"), result.removed)
    }
}
