package com.projectcitybuild.pcbridge.app.paperplugin.commands

import com.mojang.brigadier.Command
import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.exceptions.CommandSyntaxException
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType
import com.mojang.brigadier.suggestion.SuggestionProvider
import com.projectcitybuild.pcbridge.app.engineapi.EngineCommand
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.argument.CustomArgumentType
import net.kyori.adventure.text.Component
import org.bukkit.command.CommandSender
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify

class CommandMirrorTest {
    private val unavailableMessage = Component.text("unavailable")
    private val sender = mock<CommandSender>()
    private val source = mock<CommandSourceStack> {
        on { sender } doReturn sender
    }

    private fun mirror(isEngineClass: (Class<*>) -> Boolean = { false }) = CommandMirror(
        isEngineClass = isEngineClass,
        unavailableMessage = { unavailableMessage },
        unavailableError = { SimpleCommandExceptionType { "unavailable" }.create() },
    )

    private fun dispatcherWith(vararg commands: MirroredCommand) = CommandDispatcher<CommandSourceStack>().apply {
        commands.forEach { root.addChild(it.node) }
    }

    private fun warpCommand(
        calls: MutableList<String>,
        engine: String,
    ) = literal("warp")
        .then(
            argument("name", StringArgumentType.word())
                .executes { context ->
                    calls.add("$engine:${StringArgumentType.getString(context, "name")}")
                    Command.SINGLE_SUCCESS
                },
        ).toEngineCommand(description = "Teleports to a warp")

    @Test
    fun `mirrored command runs the bound engine`() {
        val calls = mutableListOf<String>()
        val mirror = mirror()
        val first = warpCommand(calls, engine = "first")
        val mirrored = mirror.mirror(first)
        val dispatcher = dispatcherWith(mirrored)

        mirror.bind(listOf(first))
        dispatcher.execute("warp spawn", source)

        mirror.bind(listOf(warpCommand(calls, engine = "second")))
        dispatcher.execute("warp market", source)

        assertEquals(listOf("first:spawn", "second:market"), calls)
        assertEquals("Teleports to a warp", mirrored.description)
    }

    @Test
    fun `mirrored command sends a message and does not run when no engine is bound`() {
        val calls = mutableListOf<String>()
        val mirror = mirror()
        val command = warpCommand(calls, engine = "first")
        val dispatcher = dispatcherWith(mirror.mirror(command))
        mirror.bind(listOf(command))
        mirror.unbind()

        val result = dispatcher.execute("warp spawn", source)

        assertEquals(0, result)
        assertTrue(calls.isEmpty())
        verify(sender).sendMessage(unavailableMessage)
    }

    @Test
    fun `mirrored requirement uses the bound engine`() {
        val mirror = mirror()
        val allowed = literal("staff").requires { true }.executes { Command.SINGLE_SUCCESS }.toEngineCommand()
        val denied = literal("staff").requires { false }.executes { Command.SINGLE_SUCCESS }.toEngineCommand()
        val mirrored = mirror.mirror(allowed)

        mirror.bind(listOf(allowed))
        assertTrue(mirrored.node.canUse(source))

        mirror.bind(listOf(denied))
        assertFalse(mirrored.node.canUse(source))
    }

    @Test
    fun `mirrored requirement allows use while no engine is bound`() {
        val mirror = mirror()
        val denied = literal("staff").requires { false }.executes { Command.SINGLE_SUCCESS }.toEngineCommand()
        val mirrored = mirror.mirror(denied)

        assertTrue(mirrored.node.canUse(source))
    }

    @Test
    fun `mirrored custom argument type parses with the bound engine type`() {
        val parsed = mutableListOf<String>()

        fun engine(prefix: String) = literal("home")
            .then(
                argument("name", PrefixArgumentType(prefix))
                    .executes { context ->
                        parsed.add(context.getArgument("name", String::class.java))
                        Command.SINGLE_SUCCESS
                    },
            ).toEngineCommand()

        val mirror = mirror(isEngineClass = { it == PrefixArgumentType::class.java })
        val first = engine(prefix = "first-")
        val mirrored = mirror.mirror(first)
        val dispatcher = dispatcherWith(mirrored)

        mirror.bind(listOf(first))
        dispatcher.execute("home base", source)
        mirror.bind(listOf(engine(prefix = "second-")))
        dispatcher.execute("home base", source)

        assertEquals(listOf("first-base", "second-base"), parsed)
        val argumentType = mirrored.node.getChild("name").let { it as com.mojang.brigadier.tree.ArgumentCommandNode<*, *> }.type
        assertTrue(argumentType is CustomArgumentType<*, *>)
        assertTrue((argumentType as CustomArgumentType<*, *>).nativeType is StringArgumentType)
    }

    @Test
    fun `mirrored custom argument type fails to parse when no engine is bound`() {
        val command = literal("home")
            .then(argument("name", PrefixArgumentType("x")).executes { Command.SINGLE_SUCCESS })
            .toEngineCommand()
        val mirror = mirror()
        val dispatcher = dispatcherWith(mirror.mirror(command))

        val parse = dispatcher.parse("home base", source)

        assertThrows<CommandSyntaxException> { dispatcher.execute(parse) }
    }

    @Test
    fun `mirrored suggestions use the bound engine`() {
        fun engine(vararg names: String) = literal("warp")
            .then(
                argument("name", StringArgumentType.word())
                    .suggests(
                        SuggestionProvider { _, builder ->
                            names.forEach(builder::suggest)
                            builder.buildFuture()
                        },
                    )
                    .executes { Command.SINGLE_SUCCESS },
            ).toEngineCommand()

        val mirror = mirror()
        val first = engine("spawn", "market")
        val dispatcher = dispatcherWith(mirror.mirror(first))

        mirror.bind(listOf(first))
        val firstSuggestions = dispatcher.getCompletionSuggestions(dispatcher.parse("warp ", source)).get()
        mirror.bind(listOf(engine("arena")))
        val secondSuggestions = dispatcher.getCompletionSuggestions(dispatcher.parse("warp ", source)).get()

        assertEquals(listOf("market", "spawn"), firstSuggestions.list.map { it.text })
        assertEquals(listOf("arena"), secondSuggestions.list.map { it.text })
    }

    @Test
    fun `mirrored custom argument type suggestions use the bound engine type`() {
        val command = literal("home")
            .then(argument("name", PrefixArgumentType("x", suggestions = listOf("base"))).executes { Command.SINGLE_SUCCESS })
            .toEngineCommand()
        val mirror = mirror()
        val dispatcher = dispatcherWith(mirror.mirror(command))
        mirror.bind(listOf(command))

        val suggestions = dispatcher.getCompletionSuggestions(dispatcher.parse("home ", source)).get()

        assertEquals(listOf("base"), suggestions.list.map { it.text })
    }

    @Test
    fun `mirrored custom argument type without suggestions uses the native type suggestions`() {
        val command = literal("home")
            .then(argument("name", PlainArgumentType()).executes { Command.SINGLE_SUCCESS })
            .toEngineCommand()
        val mirror = mirror()
        val dispatcher = dispatcherWith(mirror.mirror(command))
        mirror.bind(listOf(command))

        val suggestions = dispatcher.getCompletionSuggestions(dispatcher.parse("home ", source)).get()

        assertTrue(suggestions.isEmpty)
    }

    @Test
    fun `mirror keeps built-in argument types`() {
        val type = StringArgumentType.greedyString()
        val command = literal("say").then(argument("message", type).executes { Command.SINGLE_SUCCESS }).toEngineCommand()

        val mirrored = mirror().mirror(command)

        val node = mirrored.node.getChild("message") as com.mojang.brigadier.tree.ArgumentCommandNode<*, *>
        assertSame(type, node.type)
    }

    @Test
    fun `mirror refuses an argument type from the engine that is not a custom argument type`() {
        val command = literal("home")
            .then(argument("name", UnsupportedArgumentType()).executes { Command.SINGLE_SUCCESS })
            .toEngineCommand()
        val mirror = mirror(isEngineClass = { it == UnsupportedArgumentType::class.java })

        assertThrows<IllegalArgumentException> { mirror.mirror(command) }
    }

    @Test
    fun `mirror refuses redirects`() {
        val target = literal("teleport").executes { Command.SINGLE_SUCCESS }.build()
        val command = EngineCommand(
            node = literal("tp").redirect(target).build(),
            description = null,
        )

        assertThrows<IllegalArgumentException> { mirror().mirror(command) }
    }

    @Test
    fun `mirrored node is executable only if the engine node is executable`() {
        val command = literal("pcbridge")
            .then(literal("outbox").executes { Command.SINGLE_SUCCESS })
            .toEngineCommand()

        val mirrored = mirror().mirror(command)

        assertEquals(null, mirrored.node.command)
        assertTrue(mirrored.node.getChild("outbox").command != null)
    }
}
