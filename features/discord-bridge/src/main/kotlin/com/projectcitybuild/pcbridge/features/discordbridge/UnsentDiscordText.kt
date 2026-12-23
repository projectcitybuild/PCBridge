package com.projectcitybuild.pcbridge.features.discordbridge

import com.projectcitybuild.pcbridge.features.discordbridge.RollingDiscordWriter.Entry
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import net.dv8tion.jda.api.EmbedBuilder
import net.dv8tion.jda.api.utils.data.DataObject

/**
 * What an engine did not send, because it stopped before it was connected to
 * Discord.
 *
 * @param isStartAnnounced False if Discord did not get the message that the
 * server started.
 */
internal data class UnsentDiscordText(
    val isStartAnnounced: Boolean,
    val chat: List<Entry> = emptyList(),
    val console: List<Entry> = emptyList(),
) {
    fun serialize(): String = Json.encodeToString(
        Record(
            isStartAnnounced = isStartAnnounced,
            chat = chat.map(::toRecord),
            console = console.map(::toRecord),
        ),
    )

    @Serializable
    private data class Record(
        val isStartAnnounced: Boolean,
        val chat: List<EntryRecord>,
        val console: List<EntryRecord>,
    )

    /**
     * @param embed The embed in the JSON format of Discord.
     */
    @Serializable
    private data class EntryRecord(
        val text: String? = null,
        val embed: String? = null,
    )

    companion object {
        fun deserialize(value: String): UnsentDiscordText {
            val record = Json.decodeFromString<Record>(value)
            return UnsentDiscordText(
                isStartAnnounced = record.isStartAnnounced,
                chat = record.chat.mapNotNull(::toEntry),
                console = record.console.mapNotNull(::toEntry),
            )
        }

        private fun toRecord(entry: Entry) = when (entry) {
            is Entry.Text -> EntryRecord(text = entry.value)
            is Entry.Embed -> EntryRecord(embed = entry.value.toData().toString())
        }

        private fun toEntry(record: EntryRecord): Entry? = when {
            record.text != null -> Entry.Text(record.text)
            record.embed != null -> Entry.Embed(EmbedBuilder.fromData(DataObject.fromJson(record.embed)).build())
            else -> null
        }
    }
}
