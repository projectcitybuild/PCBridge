package com.projectcitybuild.pcbridge.app.paperplugin.commands

import com.mojang.brigadier.Command
import com.mojang.brigadier.arguments.ArgumentType
import com.mojang.brigadier.builder.ArgumentBuilder
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import com.mojang.brigadier.builder.RequiredArgumentBuilder
import com.mojang.brigadier.exceptions.CommandSyntaxException
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType
import com.mojang.brigadier.suggestion.SuggestionProvider
import com.mojang.brigadier.tree.ArgumentCommandNode
import com.mojang.brigadier.tree.CommandNode
import com.mojang.brigadier.tree.LiteralCommandNode
import com.projectcitybuild.pcbridge.app.engineapi.EngineCommand
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.MessageComponentSerializer
import io.papermc.paper.command.brigadier.argument.CustomArgumentType
import net.kyori.adventure.text.Component
import java.util.function.Predicate

private typealias Source = CommandSourceStack

/**
 * Makes copies of engine command nodes for Paper to keep.
 *
 * Paper keeps registered command nodes until the server stops. Thus a node must
 * not hold a reference to an engine class: the old code would continue to run,
 * and the old class loader would stay in memory.
 *
 * Each copy has the same literal names, argument names and native argument types
 * as the engine node. Its requirement, command, suggestions and custom argument
 * type find the node at the same path in the engine that is bound now, and call
 * that node.
 *
 * @param isEngineClass Tells if a class comes from an engine JAR.
 * @param unavailableMessage The message to send when no engine is bound.
 * @param unavailableError The parse error when no engine is bound.
 */
class CommandMirror(
    private val isEngineClass: (Class<*>) -> Boolean,
    private val unavailableMessage: () -> Component,
    private val unavailableError: () -> CommandSyntaxException = {
        val message = MessageComponentSerializer.message().serialize(unavailableMessage())
        SimpleCommandExceptionType(message).create()
    },
) {
    @Volatile
    private var roots: Map<String, CommandNode<Source>>? = null

    val isBound: Boolean
        get() = roots != null

    /**
     * Sends all calls to the nodes of [commands].
     */
    fun bind(commands: List<EngineCommand>) {
        roots = commands.associate { it.node.literal to it.node }
    }

    /**
     * Stops all calls to the engine. Commands then tell the sender that
     * PCBridge is not available.
     */
    fun unbind() {
        roots = null
    }

    /**
     * Makes a copy of [command] that sends calls to the bound engine.
     *
     * @throws IllegalArgumentException if the command tree uses a feature that
     * the copy cannot keep, such as a redirect.
     */
    fun mirror(command: EngineCommand): MirroredCommand {
        val root = command.node
        val node = mirrorNode(root, path = listOf(root.literal))
        return MirroredCommand(
            node = node as LiteralCommandNode<Source>,
            description = command.description,
        )
    }

    internal fun resolve(path: List<String>): CommandNode<Source>? {
        val current = roots ?: return null
        var node = current[path.first()] ?: return null
        for (name in path.drop(1)) {
            node = node.getChild(name) ?: return null
        }
        return node
    }

    private fun mirrorNode(
        node: CommandNode<Source>,
        path: List<String>,
    ): CommandNode<Source> {
        require(node.redirect == null) {
            "Command redirects are not supported: ${path.toCommandString()}"
        }
        return when (node) {
            is LiteralCommandNode<Source> -> configure(
                builder = LiteralArgumentBuilder.literal(node.literal),
                node = node,
                path = path,
            )
            is ArgumentCommandNode<Source, *> -> {
                @Suppress("UNCHECKED_CAST")
                val type = mirrorArgumentType(node.type, path) as ArgumentType<Any>
                val builder = RequiredArgumentBuilder.argument<Source, Any>(node.name, type)
                if (node.customSuggestions != null) {
                    builder.suggests(proxySuggestions(path))
                }
                configure(builder, node, path)
            }
            else -> throw IllegalArgumentException(
                "Command node type ${node.javaClass.name} is not supported: ${path.toCommandString()}",
            )
        }
    }

    private fun <B : ArgumentBuilder<Source, B>> configure(
        builder: B,
        node: CommandNode<Source>,
        path: List<String>,
    ): CommandNode<Source> {
        builder.requires(proxyRequirement(path))
        if (node.command != null) {
            builder.executes(proxyCommand(path))
        }
        node.children.forEach { child ->
            builder.then(mirrorNode(child, path + child.name))
        }
        return builder.build()
    }

    private fun mirrorArgumentType(
        type: ArgumentType<*>,
        path: List<String>,
    ): ArgumentType<*> {
        if (type is CustomArgumentType<*, *>) {
            val nativeType = type.nativeType
            require(!isEngineClass(nativeType.javaClass)) {
                "The native type of a custom argument must be a built-in type: ${path.toCommandString()}"
            }
            return ProxyArgumentType(
                nativeType = nativeType,
                current = { currentArgumentType(path) },
                unavailable = unavailableError,
            )
        }
        require(!isEngineClass(type.javaClass)) {
            "Argument type ${type.javaClass.name} must be a built-in type or a CustomArgumentType: " +
                path.toCommandString()
        }
        // A built-in type is a server class, thus the copy can keep it.
        return type
    }

    private fun currentArgumentType(path: List<String>): CustomArgumentType<*, *>? {
        val node = resolve(path) as? ArgumentCommandNode<*, *> ?: return null
        return node.type as? CustomArgumentType<*, *>
    }

    private fun proxyRequirement(path: List<String>) = Predicate<Source> { source ->
        if (!isBound) {
            // Keep the command visible while an engine swap is in progress.
            // The command itself refuses to run, thus this is safe.
            return@Predicate true
        }
        resolve(path)?.requirement?.test(source) ?: false
    }

    private fun proxyCommand(path: List<String>) = Command<Source> { context ->
        val target = resolve(path)?.command
        if (target == null) {
            context.source.sender.sendMessage(unavailableMessage())
            return@Command 0
        }
        target.run(context)
    }

    private fun proxySuggestions(path: List<String>) = SuggestionProvider<Source> { context, builder ->
        val target = resolve(path) as? ArgumentCommandNode<Source, *>
        val suggestions = target?.customSuggestions
        suggestions?.getSuggestions(context, builder) ?: builder.buildFuture()
    }
}

internal fun List<String>.toCommandString() = joinToString(separator = " ", prefix = "/")
