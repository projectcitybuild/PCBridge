package com.projectcitybuild.pcbridge.features.chatbadge.domain.repositories

import com.projectcitybuild.pcbridge.features.chatbadge.domain.ChatBadgeFormatter
import com.projectcitybuild.pcbridge.runtime.remoteconfig.RemoteConfig
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import io.github.reactivecircus.cache4k.Cache
import net.kyori.adventure.text.Component
import java.util.UUID

class ChatBadgeRepository(
    private val remoteConfig: RemoteConfig,
    private val session: SessionStore,
    private val badgeCache: Cache<UUID, CachedComponent>,
    private val badgeFormatter: ChatBadgeFormatter,
) {
    data class CachedComponent(
        val icon: Component,
        val hasBadges: Boolean,
    )

    suspend fun getComponent(playerUUID: UUID): CachedComponent {
        return badgeCache.get(playerUUID) {
            val playerSession = session.state.players[playerUUID]
            val badges =
                playerSession?.syncedValue?.badges
                    ?: emptyList()

            val config = remoteConfig.latest.config
            val icon = config.chat.badgeIcon

            CachedComponent(
                icon = badgeFormatter.format(badges, icon),
                hasBadges = badges.isNotEmpty(),
            )
        }
    }

    fun invalidate(playerUUID: UUID) {
        badgeCache.invalidate(playerUUID)
    }

    fun invalidateAll() = badgeCache.invalidateAll()
}
