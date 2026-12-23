package com.projectcitybuild.pcbridge.features.discordbridge

import net.dv8tion.jda.api.entities.Message
import net.dv8tion.jda.api.entities.MessageEmbed
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel
import net.dv8tion.jda.api.exceptions.ErrorResponseException
import net.dv8tion.jda.api.requests.ErrorResponse
import net.dv8tion.jda.api.requests.RestAction
import net.dv8tion.jda.api.requests.restaction.MessageCreateAction
import net.dv8tion.jda.api.requests.restaction.MessageEditAction
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.function.Consumer

/**
 * A Discord text channel that keeps the text that a reader of the channel sees.
 */
internal class FakeDiscordChannel {
    val messages = CopyOnWriteArrayList<String>()

    /**
     * The errors of the next requests. A request without an error is successful.
     */
    val failures = LinkedBlockingQueue<ErrorResponse>()
    private val completedRequests = LinkedBlockingQueue<Unit>()

    val channel = mock<TextChannel>().also {
        whenever(it.sendMessage(any<CharSequence>())).thenAnswer { invocation ->
            val text = invocation.getArgument<CharSequence>(0).toString()
            mock<MessageCreateAction>().completesWith {
                messages.add(text)
                message(index = messages.lastIndex)
            }
        }
        whenever(it.sendMessageEmbeds(any<Collection<MessageEmbed>>())).thenAnswer { invocation ->
            val text = invocation.getArgument<Collection<MessageEmbed>>(0).joinToString("\n") { embed -> "${embed.description}" }
            mock<MessageCreateAction>().completesWith {
                messages.add(text)
                message(index = messages.lastIndex)
            }
        }
    }

    fun awaitRequest() {
        checkNotNull(completedRequests.poll(5, TimeUnit.SECONDS)) { "The writer sent no request" }
    }

    private fun message(index: Int): Message {
        val message = mock<Message>()
        whenever(message.editMessage(any<CharSequence>())).thenAnswer { invocation ->
            val text = invocation.getArgument<CharSequence>(0).toString()
            mock<MessageEditAction>().completesWith {
                messages[index] = text
                message
            }
        }
        return message
    }

    private fun <A : RestAction<Message>> A.completesWith(result: () -> Message): A {
        whenever(queue(any(), any())).thenAnswer { invocation ->
            val failure = failures.poll()
            if (failure == null) {
                invocation.getArgument<Consumer<Message>>(0).accept(result())
            } else {
                val exception = mock<ErrorResponseException>()
                whenever(exception.errorResponse).thenReturn(failure)
                invocation.getArgument<Consumer<Throwable>>(1).accept(exception)
            }
            completedRequests.add(Unit)
        }
        return this
    }
}
