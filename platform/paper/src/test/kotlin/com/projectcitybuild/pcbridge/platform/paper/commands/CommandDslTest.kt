package com.projectcitybuild.pcbridge.platform.paper.commands

import com.mojang.brigadier.Command
import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.exceptions.CommandSyntaxException
import com.projectcitybuild.pcbridge.core.permissions.PermissionNode
import com.projectcitybuild.pcbridge.platform.paper.commands.arguments.Argument
import io.papermc.paper.command.brigadier.CommandSourceStack
import org.bukkit.command.CommandSender
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

class CommandDslTest {
    @Test
    fun `argument descriptor declares and retrieves a typed argument`() {
        val target = Argument.integer("target")
        val value = Argument.integer("value", min = 1, max = 20)
        var actualValue: Int? = null
        val definition = command("test") {
            argument(target) {
                argument(value) {
                    executes { context ->
                        actualValue = value.get(context)
                        Command.SINGLE_SUCCESS
                    }
                }
            }
        }
        val dispatcher = CommandDispatcher<CommandSourceStack>().apply {
            root.addChild(definition.node)
        }

        dispatcher.execute("test 1 12", mock())

        assertEquals(12, actualValue)
    }

    @Test
    fun `argument descriptor returns null when optional argument is absent`() {
        val value = Argument.integer("value")
        val actualValues = mutableListOf<Int?>()
        val definition = command("test") {
            executes { context ->
                actualValues += value.getOptional(context)
                Command.SINGLE_SUCCESS
            }
            argument(value) {
                executes { context ->
                    actualValues += value.getOptional(context)
                    Command.SINGLE_SUCCESS
                }
            }
        }
        val dispatcher = CommandDispatcher<CommandSourceStack>().apply {
            root.addChild(definition.node)
        }
        val source = mock<CommandSourceStack>()

        dispatcher.execute("test", source)
        dispatcher.execute("test 12", source)

        assertEquals(listOf(null, 12), actualValues)
    }

    @Test
    fun `command with many permissions needs all of them`() {
        val definition = command("test") {
            requiresPermission(PermissionNode("test.first"), PermissionNode("test.second"))
            executes { Command.SINGLE_SUCCESS }
        }

        assertTrue(definition.node.canUse(sourceWith("test.first", "test.second")))
        assertFalse(definition.node.canUse(sourceWith("test.first")))
        assertFalse(definition.node.canUse(sourceWith("test.second")))
    }

    @Test
    fun `permission of a subcommand does not apply to its parent`() {
        val definition = command("test") {
            executes { Command.SINGLE_SUCCESS }
            literal("admin") {
                requiresPermission("test.admin")
                executes { Command.SINGLE_SUCCESS }
            }
        }
        val dispatcher = CommandDispatcher<CommandSourceStack>().apply { root.addChild(definition.node) }

        assertEquals(Command.SINGLE_SUCCESS, dispatcher.execute("test", sourceWith()))
        assertThrows<CommandSyntaxException> { dispatcher.execute("test admin", sourceWith()) }
        assertEquals(Command.SINGLE_SUCCESS, dispatcher.execute("test admin", sourceWith("test.admin")))
    }

    private fun sourceWith(vararg permissions: String): CommandSourceStack {
        val sender = mock<CommandSender>()
        permissions.forEach { whenever(sender.hasPermission(it)).thenReturn(true) }
        return mock<CommandSourceStack>().also { whenever(it.sender).thenReturn(sender) }
    }
}
