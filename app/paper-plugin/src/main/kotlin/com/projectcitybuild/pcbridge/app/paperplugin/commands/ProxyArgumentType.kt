package com.projectcitybuild.pcbridge.app.paperplugin.commands

import com.mojang.brigadier.StringReader
import com.mojang.brigadier.arguments.ArgumentType
import com.mojang.brigadier.context.CommandContext
import com.mojang.brigadier.exceptions.CommandSyntaxException
import com.mojang.brigadier.suggestion.Suggestions
import com.mojang.brigadier.suggestion.SuggestionsBuilder
import io.papermc.paper.command.brigadier.argument.CustomArgumentType
import java.util.concurrent.CompletableFuture

/**
 * A custom argument type that sends each call to the argument type of the
 * engine that is bound now.
 *
 * The native type does not change, thus the client sees the same argument.
 */
internal class ProxyArgumentType(
    private val nativeType: ArgumentType<*>,
    private val current: () -> CustomArgumentType<*, *>?,
    private val unavailable: () -> CommandSyntaxException,
) : CustomArgumentType<Any, Any> {
    @Suppress("UNCHECKED_CAST")
    override fun getNativeType(): ArgumentType<Any> = nativeType as ArgumentType<Any>

    override fun parse(reader: StringReader): Any = currentOrThrow().parse(reader) as Any

    override fun <S : Any> parse(
        reader: StringReader,
        source: S,
    ): Any = currentOrThrow().parse(reader, source) as Any

    override fun <S : Any> listSuggestions(
        context: CommandContext<S>,
        builder: SuggestionsBuilder,
    ): CompletableFuture<Suggestions> {
        val type = current() ?: return builder.buildFuture()
        if (!overridesSuggestions.get(type.javaClass)) {
            // The engine type uses the default behavior. Use the suggestions
            // of the native type, as a copy without a proxy would.
            return nativeType.listSuggestions(context, builder)
        }
        return type.listSuggestions(context, builder)
    }

    private fun currentOrThrow(): CustomArgumentType<*, *> = current() ?: throw unavailable()

    private companion object {
        /**
         * Tells if an argument type class has its own suggestions. A
         * [ClassValue] keeps the result on the class, thus it does not keep a
         * engine class in memory.
         */
        val overridesSuggestions = object : ClassValue<Boolean>() {
            override fun computeValue(type: Class<*>): Boolean {
                val method = type.getMethod(
                    "listSuggestions",
                    CommandContext::class.java,
                    SuggestionsBuilder::class.java,
                )
                return method.declaringClass != CustomArgumentType::class.java &&
                    method.declaringClass != ArgumentType::class.java
            }
        }
    }
}
