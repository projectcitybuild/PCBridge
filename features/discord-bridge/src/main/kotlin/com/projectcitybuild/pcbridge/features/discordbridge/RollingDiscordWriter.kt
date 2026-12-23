package com.projectcitybuild.pcbridge.features.discordbridge

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import net.dv8tion.jda.api.entities.Message
import net.dv8tion.jda.api.entities.MessageEmbed
import net.dv8tion.jda.api.entities.channel.middleman.MessageChannel
import net.dv8tion.jda.api.exceptions.ErrorResponseException
import net.dv8tion.jda.api.requests.ErrorResponse
import net.dv8tion.jda.api.requests.RestAction
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.time.Duration.Companion.milliseconds

/**
 * Sends text and embeds to a Discord channel in batches.
 *
 * The writer accepts entries before [start], and sends them when it starts.
 */
internal class RollingDiscordWriter(
    private val refreshRateMillis: Long,
    private val codeBlocks: Boolean = false,
) {
    sealed interface Entry {
        data class Text(
            val value: String,
        ) : Entry

        data class Embed(
            val value: MessageEmbed,
        ) : Entry
    }

    private val queue = Channel<Entry>(capacity = 10_000)
    private val dropped = AtomicLong()
    private val scope = CoroutineScope(Dispatchers.IO)
    private val stopping = CompletableDeferred<Unit>()

    @Volatile
    private var acceptingEntries = true
    private lateinit var channel: MessageChannel
    private var worker: Job? = null
    private var activeMessage: Message? = null
    private var activeType: Type? = null
    private var activeText = ""
    private var activeEmbeds = emptyList<MessageEmbed>()

    private enum class Type {
        TEXT,
        EMBEDS,
    }

    /**
     * @param acceptsEmbeds False if the bot cannot send embeds in [channel].
     */
    fun start(
        channel: MessageChannel,
        acceptsEmbeds: Boolean = true,
    ) {
        check(worker == null) { "Rolling writer is already running" }
        this.channel = channel

        worker = scope.launch {
            while (isActive) {
                val first = queue.receiveCatching().getOrNull() ?: break
                // Collect more entries for the batch. A stop ends this wait,
                // because no engine is active in a hot reload until it stops.
                withTimeoutOrNull(refreshRateMillis.coerceAtLeast(1L).milliseconds) { stopping.await() }
                val batch = mutableListOf(first)
                while (true) {
                    val next = queue.tryReceive().getOrNull() ?: break
                    batch.add(next)
                }
                try {
                    process(if (acceptsEmbeds) batch else batch.filter { it is Entry.Text })
                } catch (failure: CancellationException) {
                    throw failure
                } catch (failure: Throwable) {
                    dropped.addAndGet(batch.size.toLong())
                    System.err.println(
                        "PCBridge Discord writer failed to process a batch; " +
                            "dropped ${batch.size} entries: ${failure.javaClass.simpleName}",
                    )
                    activeMessage = null
                    activeText = ""
                    activeEmbeds = emptyList()
                }
            }
        }
    }

    fun append(entry: Entry) = enqueue(entry)

    fun append(text: String) = enqueue(Entry.Text(text))

    fun append(embed: MessageEmbed) = enqueue(Entry.Embed(embed))

    private fun enqueue(entry: Entry) {
        if (!acceptingEntries) {
            reportDrop("writer is stopping")
            return
        }
        if (queue.trySend(entry).isFailure) {
            reportDrop("queue is full")
        }
    }

    private fun reportDrop(reason: String) {
        val totalDropped = dropped.incrementAndGet()
        if (totalDropped == 1L || totalDropped % 100L == 0L) {
            System.err.println("PCBridge Discord $reason; dropped $totalDropped entries")
        }
    }

    private suspend fun process(batch: List<Entry>) {
        var index = 0
        while (index < batch.size) {
            val type = if (batch[index] is Entry.Text) Type.TEXT else Type.EMBEDS
            select(type)
            when (type) {
                Type.TEXT -> {
                    val entries = mutableListOf<String>()
                    while (index < batch.size && batch[index] is Entry.Text) {
                        entries.add((batch[index] as Entry.Text).value)
                        index++
                    }
                    addText(entries)
                }
                Type.EMBEDS -> {
                    val entries = mutableListOf<MessageEmbed>()
                    while (index < batch.size && batch[index] is Entry.Embed) {
                        entries.add((batch[index] as Entry.Embed).value)
                        index++
                    }
                    addEmbeds(entries)
                }
            }
        }
    }

    private fun select(type: Type) {
        if (activeType == type) return
        activeMessage = null
        activeType = type
        activeText = ""
        activeEmbeds = emptyList()
    }

    private suspend fun addText(texts: List<String>) {
        var dirty = false
        texts.forEach { text ->
            splitToParts(text, MAX_TEXT_LENGTH - codeBlockOverhead()).forEachIndexed { partIndex, part ->
                val separator = if (activeText.isEmpty() || partIndex > 0) "" else "\n"
                if (activeText.length + separator.length + part.length > MAX_TEXT_LENGTH - codeBlockOverhead()) {
                    if (dirty) publishText(activeText)
                    activeMessage = null
                    activeText = ""
                    dirty = false
                }
                val nextSeparator = if (activeText.isEmpty() || partIndex > 0) "" else "\n"
                activeText += nextSeparator + part
                dirty = true
            }
        }
        if (dirty) publishText(activeText)
    }

    private suspend fun addEmbeds(embeds: List<MessageEmbed>) {
        var dirty = false
        embeds.forEach { embed ->
            val embedLength = embedTextLength(embed)
            if (activeEmbeds.isNotEmpty() &&
                (activeEmbeds.size >= MAX_EMBEDS || activeEmbeds.sumOf(::embedTextLength) + embedLength > MAX_EMBED_TEXT_LENGTH)
            ) {
                if (dirty) publishEmbeds(activeEmbeds)
                activeMessage = null
                activeEmbeds = emptyList()
                dirty = false
            }
            activeEmbeds = activeEmbeds + embed
            dirty = true
        }
        if (dirty) publishEmbeds(activeEmbeds)
    }

    private suspend fun publishText(text: String) {
        val body = if (codeBlocks) "```\n$text\n```" else text
        activeMessage = retrying {
            activeMessage?.editMessage(body)?.await()
                ?: channel.sendMessage(body).await()
        }
    }

    private suspend fun publishEmbeds(embeds: List<MessageEmbed>) {
        activeMessage = retrying {
            activeMessage?.editMessageEmbeds(embeds)?.await()
                ?: channel.sendMessageEmbeds(embeds).await()
        }
    }

    private suspend fun <T : Message> retrying(action: suspend () -> T): T? {
        var lastFailure: Throwable? = null
        repeat(MAX_ATTEMPTS) { attempt ->
            try {
                return action()
            } catch (failure: Throwable) {
                if (failure is CancellationException) throw failure
                lastFailure = failure
                if (failure is ErrorResponseException && failure.errorResponse == ErrorResponse.UNKNOWN_MESSAGE) {
                    activeMessage = null
                } else if (failure is ErrorResponseException && failure.errorResponse != ErrorResponse.UNKNOWN_MESSAGE) {
                    lastFailure = failure
                    return abandon(failure)
                }
                if (attempt < MAX_ATTEMPTS - 1) delay(RETRY_DELAY_MILLIS * (attempt + 1))
            }
        }
        val failure = lastFailure ?: IllegalStateException("Discord write failed without an error")
        return abandon(failure)
    }

    private fun abandon(failure: Throwable): Nothing? {
        val count = dropped.incrementAndGet()
        System.err.println(
            "PCBridge could not forward a Discord batch; dropped count is $count (${failure.javaClass.simpleName})",
        )
        activeMessage = null
        activeText = ""
        activeEmbeds = emptyList()
        return null
    }

    /**
     * Sends the entries in the queue immediately, and then stops.
     */
    suspend fun shutdown() {
        acceptingEntries = false
        queue.close()
        stopping.complete(Unit)
        val activeWorker = worker ?: return
        activeWorker.join()
        worker = null
    }

    /**
     * Stops a writer that did not start, and gets its entries.
     */
    fun takeUnsent(): List<Entry> {
        check(worker == null) { "The writer sends its entries" }
        acceptingEntries = false
        queue.close()
        return generateSequence { queue.tryReceive().getOrNull() }.toList()
    }

    fun stopImmediately() {
        acceptingEntries = false
        queue.close()
        worker?.cancel()
        worker = null
        scope.cancel()
    }

    private fun codeBlockOverhead() = if (codeBlocks) 8 else 0

    private fun splitToParts(
        value: String,
        maxLength: Int,
    ): List<String> {
        if (value.isEmpty()) return listOf("")
        val result = mutableListOf<String>()
        var start = 0
        while (start < value.length) {
            var hardEnd = start
            while (hardEnd < value.length) {
                val nextEnd = hardEnd + Character.charCount(value.codePointAt(hardEnd))
                if (nextEnd - start > maxLength) break
                hardEnd = nextEnd
            }
            val newline = value.lastIndexOf('\n', hardEnd - 1).takeIf { it >= start }
            val end = if (newline != null && newline > start) newline + 1 else hardEnd
            result.add(value.substring(start, end))
            start = end
        }
        return result
    }

    private fun embedTextLength(embed: MessageEmbed): Int = embed.title.orEmpty().length +
        embed.description.orEmpty().length +
        embed.author
            ?.name
            .orEmpty()
            .length +
        embed.footer
            ?.text
            .orEmpty()
            .length +
        embed.fields.sumOf {
            it.name.orEmpty().length + it.value.orEmpty().length
        }

    private companion object {
        const val MAX_TEXT_LENGTH = 1_850
        const val MAX_EMBEDS = 10
        const val MAX_EMBED_TEXT_LENGTH = 5_500
        const val MAX_ATTEMPTS = 3
        const val RETRY_DELAY_MILLIS = 500L
    }
}

internal suspend fun <T> RestAction<T>.await(): T = suspendCancellableCoroutine { continuation ->
    queue(
        { result ->
            if (continuation.isActive) continuation.resume(result)
        },
        { failure ->
            if (continuation.isActive) continuation.resumeWithException(failure)
        },
    )
}
