package com.projectcitybuild.pcbridge.app.paperplugin.commands

import com.mojang.brigadier.arguments.ArgumentType
import com.mojang.brigadier.arguments.BoolArgumentType
import com.mojang.brigadier.arguments.DoubleArgumentType
import com.mojang.brigadier.arguments.FloatArgumentType
import com.mojang.brigadier.arguments.IntegerArgumentType
import com.mojang.brigadier.arguments.LongArgumentType
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.tree.ArgumentCommandNode
import com.mojang.brigadier.tree.CommandNode
import com.mojang.brigadier.tree.LiteralCommandNode
import com.projectcitybuild.pcbridge.app.engineapi.EngineCommand
import io.papermc.paper.command.brigadier.argument.CustomArgumentType

/**
 * The shape of a command tree: each node path, with the properties that the
 * command copies registered with Paper keep.
 *
 * Two engines with the same fingerprint can use the same command copies. Thus
 * the loader can swap them without a restart.
 */
data class CommandFingerprint(
    val entries: Set<String>,
) {
    /**
     * Gets the differences from this fingerprint to [other].
     */
    fun diff(other: CommandFingerprint) = CommandFingerprintDiff(
        added = (other.entries - entries).sorted(),
        removed = (entries - other.entries).sorted(),
    )

    companion object {
        fun of(commands: List<EngineCommand>): CommandFingerprint {
            val entries = mutableSetOf<String>()
            commands.forEach { command ->
                describe(
                    node = command.node,
                    path = listOf(command.node.literal),
                    description = command.description,
                    entries = entries,
                )
            }
            return CommandFingerprint(entries)
        }

        private fun describe(
            node: CommandNode<*>,
            path: List<String>,
            description: String?,
            entries: MutableSet<String>,
        ) {
            val attributes = buildList {
                if (node.command != null) add("executes")
                if (node is ArgumentCommandNode<*, *> && node.customSuggestions != null) add("suggests")
                if (node.redirect != null) add("redirects")
                if (!description.isNullOrEmpty()) add("description=\"$description\"")
            }
            entries.add(
                path.toCommandString() +
                    attributes.joinToString(separator = ", ", prefix = " [", postfix = "]").takeIf { attributes.isNotEmpty() }.orEmpty(),
            )
            node.children.forEach { child ->
                describe(
                    node = child,
                    path = path + child.segment(),
                    description = null,
                    entries = entries,
                )
            }
        }

        private fun CommandNode<*>.segment(): String = when (this) {
            is LiteralCommandNode<*> -> literal
            is ArgumentCommandNode<*, *> -> "<$name: ${describeArgumentType(type)}>"
            else -> "?${javaClass.name}:$name"
        }
    }
}

/**
 * The differences between two command fingerprints.
 */
data class CommandFingerprintDiff(
    val added: List<String>,
    val removed: List<String>,
) {
    val isEmpty: Boolean
        get() = added.isEmpty() && removed.isEmpty()
}

internal fun describeArgumentType(type: ArgumentType<*>): String = when (type) {
    is CustomArgumentType<*, *> -> "custom ${describeArgumentType(type.nativeType)}"
    is StringArgumentType -> "string(${type.type.name.lowercase()})"
    is BoolArgumentType -> "bool"
    is IntegerArgumentType -> "integer(${type.minimum}..${type.maximum})"
    is LongArgumentType -> "long(${type.minimum}..${type.maximum})"
    is FloatArgumentType -> "float(${type.minimum}..${type.maximum})"
    is DoubleArgumentType -> "double(${type.minimum}..${type.maximum})"
    else -> {
        // Other built-in types are server classes. Use the class name, and the
        // text form if the class gives one.
        val overridesToString = type.javaClass.getMethod("toString").declaringClass != Any::class.java
        if (overridesToString) "${type.javaClass.name}($type)" else type.javaClass.name
    }
}
