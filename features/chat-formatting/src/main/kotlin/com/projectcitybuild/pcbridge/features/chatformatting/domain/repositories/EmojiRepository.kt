package com.projectcitybuild.pcbridge.features.chatformatting.domain.repositories

import com.projectcitybuild.pcbridge.runtime.remoteconfig.RemoteConfig
import java.util.regex.Pattern

class EmojiRepository(
    remoteConfig: RemoteConfig,
) {
    private var mapping: Map<String, String> = mapOf()
    private var pattern: Pattern? = null

    init {
        set(remoteConfig.latest.config.emojis)
    }

    /**
     * Matches each emoji placeholder, or null if there are no emojis.
     */
    val emojiPattern: Pattern?
        get() = pattern

    fun emoji(placeholder: String): String? = mapping[placeholder.lowercase()]

    fun set(emojis: Map<String, String>) {
        mapping = emojis
            .filterKeys { it.isNotEmpty() }
            .mapKeys { (placeholder, _) -> placeholder.lowercase() }
        pattern = mapping.keys
            .takeIf { it.isNotEmpty() }
            ?.joinToString(separator = "|", transform = Pattern::quote)
            ?.let { Pattern.compile(it, Pattern.CASE_INSENSITIVE) }
    }
}
