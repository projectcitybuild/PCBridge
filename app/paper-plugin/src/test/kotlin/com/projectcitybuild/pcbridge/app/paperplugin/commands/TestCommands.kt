package com.projectcitybuild.pcbridge.app.paperplugin.commands

import com.mojang.brigadier.StringReader
import com.mojang.brigadier.arguments.ArgumentType
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import com.mojang.brigadier.builder.RequiredArgumentBuilder
import com.mojang.brigadier.context.CommandContext
import com.mojang.brigadier.suggestion.Suggestions
import com.mojang.brigadier.suggestion.SuggestionsBuilder
import com.projectcitybuild.pcbridge.app.engineapi.EngineCommand
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.argument.CustomArgumentType
import java.util.concurrent.CompletableFuture

internal fun literal(name: String): LiteralArgumentBuilder<CommandSourceStack> = LiteralArgumentBuilder.literal(name)

internal fun <T> argument(
    name: String,
    type: ArgumentType<T>,
): RequiredArgumentBuilder<CommandSourceStack, T> = RequiredArgumentBuilder.argument(name, type)

internal fun LiteralArgumentBuilder<CommandSourceStack>.toEngineCommand(description: String? = null) = EngineCommand(
    node = build(),
    description = description,
)

/**
 * A custom argument type, as an engine declares one. It adds [prefix] to the
 * parsed word.
 */
internal class PrefixArgumentType(
    private val prefix: String,
    private val suggestions: List<String> = emptyList(),
) : CustomArgumentType.Converted<String, String> {
    override fun getNativeType(): ArgumentType<String> = StringArgumentType.word()

    override fun convert(nativeType: String): String = prefix + nativeType

    override fun <S : Any> listSuggestions(
        context: CommandContext<S>,
        builder: SuggestionsBuilder,
    ): CompletableFuture<Suggestions> {
        suggestions.forEach(builder::suggest)
        return builder.buildFuture()
    }
}

/**
 * A custom argument type without its own suggestions.
 */
internal class PlainArgumentType : CustomArgumentType.Converted<String, String> {
    override fun getNativeType(): ArgumentType<String> = StringArgumentType.word()

    override fun convert(nativeType: String): String = nativeType
}

/**
 * An argument type that Paper cannot register, because it is not built in and
 * not a custom argument type.
 */
internal class UnsupportedArgumentType : ArgumentType<String> {
    override fun parse(reader: StringReader): String = reader.readUnquotedString()
}
