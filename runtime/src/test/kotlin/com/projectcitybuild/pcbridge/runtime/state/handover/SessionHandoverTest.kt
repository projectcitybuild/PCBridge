package com.projectcitybuild.pcbridge.runtime.state.handover

import com.projectcitybuild.pcbridge.core.datetime.services.LocalizedTime
import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.core.observability.errors.ErrorTracker
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionAuthData
import com.projectcitybuild.pcbridge.core.testsupport.apiAccount
import com.projectcitybuild.pcbridge.core.testsupport.apiPlayerData
import com.projectcitybuild.pcbridge.platform.paper.events.SpigotEventBroadcaster
import com.projectcitybuild.pcbridge.runtime.connection.ConnectionAuthorizer
import com.projectcitybuild.pcbridge.runtime.connection.ConnectionReauthorizer
import com.projectcitybuild.pcbridge.runtime.connection.ConnectionRepository
import com.projectcitybuild.pcbridge.runtime.connection.events.ConnectionPermittedEvent
import com.projectcitybuild.pcbridge.runtime.connection.middleware.ConnectionMiddleware
import com.projectcitybuild.pcbridge.runtime.connection.middleware.ConnectionMiddlewareChain
import com.projectcitybuild.pcbridge.runtime.connection.middleware.ConnectionResult
import com.projectcitybuild.pcbridge.runtime.lifecycle.MissedJoinAction
import com.projectcitybuild.pcbridge.runtime.lifecycle.OnlinePlayerResumeAction
import com.projectcitybuild.pcbridge.runtime.state.data.Loadout
import com.projectcitybuild.pcbridge.runtime.state.data.OpElevation
import com.projectcitybuild.pcbridge.runtime.state.data.OwnedCosmetic
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerBadge
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerProfile
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerRole
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSession
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSyncedState
import com.projectcitybuild.pcbridge.runtime.state.data.PurchasedPermission
import com.projectcitybuild.pcbridge.runtime.state.data.TeleportMode
import com.projectcitybuild.pcbridge.runtime.state.events.PlayerStateCreatedEvent
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import net.kyori.adventure.text.Component
import org.bukkit.Location
import org.bukkit.OfflinePlayer
import org.bukkit.Server
import org.bukkit.entity.Player
import org.bukkit.event.Event
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import java.net.InetAddress
import java.net.InetSocketAddress
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.time.Duration.Companion.seconds

class SessionHandoverTest {
    private val errorTracker = mock<ErrorTracker>()
    private val time = LocalizedTime(Clock.fixed(Instant.parse("2026-11-28T00:01:00Z"), ZoneOffset.UTC))
    private val server = mock<Server>()
    private val connectionRepository = mock<ConnectionRepository>()
    private val eventBroadcaster = mock<SpigotEventBroadcaster>()
    private val middlewares = ConnectionMiddlewareChain()

    private val resumed = mutableListOf<UUID>()
    private val missedJoins = mutableListOf<UUID>()
    private val launched = CopyOnWriteArrayList<Job>()

    private fun handover(session: SessionStore) = SessionHandover(
        session = session,
        server = server,
        reauthorizer = ConnectionReauthorizer(
            session = session,
            authorizer = ConnectionAuthorizer(connectionRepository, middlewares),
            eventBroadcaster = eventBroadcaster,
            errorTracker = errorTracker,
            minecraftDispatcher = { Dispatchers.Unconfined },
        ),
        connectionRepository = connectionRepository,
        eventBroadcaster = eventBroadcaster,
        time = time,
        errorTracker = errorTracker,
        minecraftDispatcher = { Dispatchers.Unconfined },
        resumeActions = { listOf(OnlinePlayerResumeAction { resumed.add(it.uniqueId) }) },
        missedJoinActions = { listOf(MissedJoinAction { missedJoins.add(it.uniqueId) }) },
        launch = { work -> CoroutineScope(Dispatchers.Default).launch { work() }.also(launched::add) },
    )

    private suspend fun SessionHandover.restoreAndResume(serialized: String?) {
        restore(serialized)
        resume()
        launched.joinAll()
    }

    private val validSession = PlayerSession(
        synced = PlayerSyncedState.Valid(
            player = PlayerProfile(
                id = 7,
                lastSeenAt = "2026-11-27T00:00:00.000000Z",
                connectionFlagged = true,
                teleportMode = TeleportMode.AUTO,
            ),
            roles = listOf(PlayerRole(1, "Admin", "admin", "Hover", "[Admin]", "staff", 10)),
            badges = listOf(PlayerBadge("Veteran", "*")),
            opElevation = OpElevation(
                id = 5,
                playerId = 7,
                reason = "Testing",
                startedAt = Instant.parse("2026-11-28T00:00:00Z"),
                endsAt = Instant.parse("2026-11-28T01:00:00Z"),
            ),
            purchasedPermissions = listOf(PurchasedPermission("pcbridge.build.nightvision")),
            cosmetics = listOf(OwnedCosmetic("trail.flame", expiresAt = Instant.parse("2026-12-28T00:00:00Z"))),
            loadout = Loadout(listOf("trail.flame"), changedAt = Instant.parse("2026-11-28T00:00:00.123Z")),
        ),
        connectedAt = LocalDateTime.parse("2026-11-28T00:00:00"),
        afkStartedAt = Instant.parse("2026-11-28T00:00:30Z"),
    )

    @Test
    fun `export then resume restores the session without authorization`() = runTest {
        val uuid = UUID.randomUUID()
        val oldStore = SessionStore()
        oldStore.mutate { it.copy(players = mapOf(uuid to validSession)) }
        val exported = handover(oldStore).export()
        val player = mock<Player>()
        whenever(player.uniqueId).thenReturn(uuid)
        whenever(server.onlinePlayers).thenReturn(listOf(player))
        val newStore = SessionStore()

        handover(newStore).restoreAndResume(exported)

        assertEquals(validSession, newStore.state.players[uuid])
        val events = argumentCaptor<Event>()
        verify(eventBroadcaster).broadcast(events.capture())
        val created = events.firstValue as PlayerStateCreatedEvent
        assertEquals(uuid, created.playerUUID)
        assertEquals(validSession, created.state)
        verify(connectionRepository, never()).auth(any(), anyOrNull())
    }

    @Test
    fun `a nickname survives the handover`() = runTest {
        val uuid = UUID.randomUUID()
        val session = validSession.copy(
            synced = PlayerSyncedState.Valid(player = PlayerProfile(id = 7, nickname = "Builder")),
        )
        val oldStore = SessionStore()
        oldStore.mutate { it.copy(players = mapOf(uuid to session)) }
        val player = mock<Player>()
        whenever(player.uniqueId).thenReturn(uuid)
        whenever(server.onlinePlayers).thenReturn(listOf(player))
        val newStore = SessionStore()

        handover(newStore).restoreAndResume(handover(oldStore).export())

        assertEquals(session, newStore.state.players[uuid])
    }

    @Test
    fun `a mute survives the handover`() = runTest {
        val uuid = UUID.randomUUID()
        val session = validSession.copy(
            synced = PlayerSyncedState.Valid(player = PlayerProfile(id = 7, muted = true)),
        )
        val oldStore = SessionStore()
        oldStore.mutate { it.copy(players = mapOf(uuid to session)) }
        val player = mock<Player>()
        whenever(player.uniqueId).thenReturn(uuid)
        whenever(server.onlinePlayers).thenReturn(listOf(player))
        val newStore = SessionStore()

        handover(newStore).restoreAndResume(handover(oldStore).export())

        assertEquals(session, newStore.state.players[uuid])
    }

    @Test
    fun `unavailable synced state survives the handover`() = runTest {
        val uuid = UUID.randomUUID()
        val session = PlayerSession(
            synced = PlayerSyncedState.Unavailable,
            connectedAt = LocalDateTime.parse("2026-11-28T00:00:00"),
        )
        val oldStore = SessionStore()
        oldStore.mutate { it.copy(players = mapOf(uuid to session)) }
        val player = mock<Player>()
        whenever(player.uniqueId).thenReturn(uuid)
        whenever(server.onlinePlayers).thenReturn(listOf(player))
        val newStore = SessionStore()

        handover(newStore).restoreAndResume(handover(oldStore).export())

        assertEquals(session, newStore.state.players[uuid])
    }

    @Test
    fun `online player without a handover session is authorized again`() = runTest {
        val uuid = UUID.randomUUID()
        val player = mock<Player>()
        whenever(player.uniqueId).thenReturn(uuid)
        whenever(player.isOnline).thenReturn(true)
        whenever(player.address).thenReturn(InetSocketAddress(InetAddress.getLoopbackAddress(), 25565))
        whenever(server.onlinePlayers).thenReturn(listOf(player))
        val playerData = apiPlayerData(account = apiAccount())
        whenever(connectionRepository.auth(any(), anyOrNull())).thenReturn(MinecraftConnectionAuthData(bans = null, player = playerData))

        handover(SessionStore()).restoreAndResume(serialized = null)

        val events = argumentCaptor<Event>()
        verify(eventBroadcaster).broadcast(events.capture())
        val permitted = events.firstValue as ConnectionPermittedEvent
        assertEquals(uuid, permitted.playerUUID)
        assertEquals(playerData, permitted.playerData)
        verify(player, never()).kick(any())
    }

    @Test
    fun `unknown handover version falls back to authorization`() = runTest {
        val uuid = UUID.randomUUID()
        val player = mock<Player>()
        whenever(player.uniqueId).thenReturn(uuid)
        whenever(player.isOnline).thenReturn(true)
        whenever(player.address).thenReturn(InetSocketAddress(InetAddress.getLoopbackAddress(), 25565))
        whenever(server.onlinePlayers).thenReturn(listOf(player))
        whenever(connectionRepository.auth(any(), anyOrNull())).thenReturn(MinecraftConnectionAuthData(bans = null, player = null))
        val newStore = SessionStore()

        handover(newStore).restoreAndResume("""{"version":999,"players":[{"uuid":"$uuid","connectedAt":"2026-11-28T00:00"}]}""")

        assertTrue(newStore.state.players.isEmpty())
        verify(connectionRepository).auth(any(), anyOrNull())
    }

    @Test
    fun `unreadable handover falls back to authorization`() = runTest {
        val player = mock<Player>()
        whenever(player.uniqueId).thenReturn(UUID.randomUUID())
        whenever(player.isOnline).thenReturn(true)
        whenever(player.address).thenReturn(InetSocketAddress(InetAddress.getLoopbackAddress(), 25565))
        whenever(server.onlinePlayers).thenReturn(listOf(player))
        whenever(connectionRepository.auth(any(), anyOrNull())).thenReturn(MinecraftConnectionAuthData(bans = null, player = null))

        handover(SessionStore()).restoreAndResume("not json")

        verify(connectionRepository).auth(any(), anyOrNull())
    }

    @Test
    fun `document in the format of an older engine causes a new authorization without an error report`() = runTest {
        val uuid = UUID.randomUUID()
        val player = mock<Player>()
        whenever(player.uniqueId).thenReturn(uuid)
        whenever(player.isOnline).thenReturn(true)
        whenever(player.address).thenReturn(InetSocketAddress(InetAddress.getLoopbackAddress(), 25565))
        whenever(server.onlinePlayers).thenReturn(listOf(player))
        whenever(connectionRepository.auth(any(), anyOrNull())).thenReturn(MinecraftConnectionAuthData(bans = null, player = null))

        handover(SessionStore()).restoreAndResume(
            """
            {"version":1,"players":[{
                "uuid":"$uuid",
                "connectedAt":"2026-11-28T00:00",
                "synced":{"account":{"id":"1","username":"account"}}
            }]}
            """,
        )

        verify(connectionRepository).auth(any(), anyOrNull())
        verifyNoInteractions(errorTracker)
    }

    @Test
    fun `sessions from a version 2 engine continue without authorization`() = runTest {
        // A version 2 engine made this file. Do not change it.
        val exported = checkNotNull(javaClass.getResource("/session-handover/v2.json")).readText()
        val uuid = UUID.fromString("00000000-0000-0000-0000-000000000001")
        val unavailable = UUID.fromString("00000000-0000-0000-0000-000000000002")
        val players = listOf(uuid, unavailable).map { id ->
            mock<Player>().also { whenever(it.uniqueId).thenReturn(id) }
        }
        whenever(server.onlinePlayers).thenReturn(players)
        val newStore = SessionStore()

        handover(newStore).restoreAndResume(exported)

        val connectedAt = LocalDateTime.parse("2026-01-01T09:30:00")
        assertEquals(
            mapOf(
                uuid to PlayerSession(
                    synced = PlayerSyncedState.Valid(
                        player = PlayerProfile(id = 1, lastSeenAt = "2026-01-01T00:00:00.000000Z", connectionFlagged = true),
                        roles = listOf(
                            PlayerRole(1, "Trusted", "trusted", "Trusted \"player\"", "<green>[T]</green>", "trust", 5),
                            PlayerRole(id = 2, name = "Member"),
                        ),
                        badges = listOf(PlayerBadge("Anniversary <3", "★")),
                        opElevation = OpElevation(
                            id = 7,
                            playerId = 1,
                            reason = "Repair",
                            startedAt = Instant.parse("2026-01-01T10:00:00Z"),
                            endsAt = Instant.parse("2026-01-01T11:00:00Z"),
                        ),
                    ),
                    connectedAt = connectedAt,
                    afkStartedAt = Instant.parse("2026-01-01T10:15:00Z"),
                    entityId = 42,
                ),
                unavailable to PlayerSession(PlayerSyncedState.Unavailable, connectedAt),
            ),
            newStore.state.players,
        )
        verify(connectionRepository, never()).auth(any(), anyOrNull())
        verifyNoInteractions(errorTracker)
    }

    @Test
    fun `sessions from a version 3 engine continue without authorization`() = runTest {
        // This is the format of a version 3 engine. Do not change it.
        val exported = checkNotNull(javaClass.getResource("/session-handover/v3.json")).readText()
        val uuid = UUID.fromString("00000000-0000-0000-0000-000000000001")
        val player = mock<Player>()
        whenever(player.uniqueId).thenReturn(uuid)
        whenever(server.onlinePlayers).thenReturn(listOf(player))
        val newStore = SessionStore()

        handover(newStore).restoreAndResume(exported)

        val synced = validSession.syncedValue!!
        assertEquals(
            validSession.copy(
                // A version 3 engine did not know the other values.
                synced = PlayerSyncedState.Valid(
                    player = synced.player!!.copy(teleportMode = TeleportMode.REQUEST),
                    roles = synced.roles,
                    badges = synced.badges,
                    opElevation = synced.opElevation,
                ),
                entityId = 42,
            ),
            newStore.state.players[uuid],
        )
        verify(connectionRepository, never()).auth(any(), anyOrNull())
        verifyNoInteractions(errorTracker)
    }

    @Test
    fun `the format of the current version does not change`() {
        val uuid = UUID.fromString("00000000-0000-0000-0000-000000000001")

        val exported = Json.encodeToString(
            SessionHandoverDocument.serializer(),
            SessionHandoverDocument(
                version = SessionHandoverDocument.CURRENT_VERSION,
                players = listOf(PlayerSessionRecord.from(uuid, validSession.copy(entityId = 42))),
            ),
        )

        // If this fails, increment the version and add an upgrade.
        assertEquals(
            Json.parseToJsonElement(
                """
                {"version":4,"players":[{
                    "uuid":"$uuid",
                    "connectedAt":"2026-11-28T00:00",
                    "afkStartedAt":"2026-11-28T00:00:30Z",
                    "synced":{
                        "player":{"id":7,"lastSeenAt":"2026-11-27T00:00:00.000000Z","connectionFlagged":true,"teleportMode":"AUTO"},
                        "roles":[{
                            "id":1,"name":"Admin","minecraftName":"admin","minecraftHoverText":"Hover",
                            "minecraftDisplayName":"[Admin]","roleType":"staff","displayPriority":10
                        }],
                        "badges":[{"displayName":"Veteran","unicodeIcon":"*"}],
                        "opElevation":{
                            "id":5,"playerId":7,"reason":"Testing",
                            "startedAt":"2026-11-28T00:00:00Z","endsAt":"2026-11-28T01:00:00Z"
                        },
                        "purchasedPermissions":[{"id":"pcbridge.build.nightvision"}],
                        "cosmetics":[{"id":"trail.flame","expiresAt":"2026-12-28T00:00:00Z"}],
                        "loadout":{"cosmeticIds":["trail.flame"],"changedAt":"2026-11-28T00:00:00.123Z"}
                    },
                    "entityId":42
                }]}
                """,
            ),
            Json.parseToJsonElement(exported),
        )
    }

    @Test
    fun `player who is denied on authorization again is kicked`() = runTest {
        val player = mock<Player>()
        whenever(player.uniqueId).thenReturn(UUID.randomUUID())
        whenever(player.isOnline).thenReturn(true)
        whenever(player.address).thenReturn(InetSocketAddress(InetAddress.getLoopbackAddress(), 25565))
        whenever(server.onlinePlayers).thenReturn(listOf(player))
        whenever(connectionRepository.auth(any(), anyOrNull())).thenReturn(MinecraftConnectionAuthData(bans = null, player = null))
        val reason = Component.text("Banned")
        middlewares.register(
            object : ConnectionMiddleware {
                override suspend fun handle(
                    uuid: UUID,
                    ip: InetAddress,
                    authorization: MinecraftConnectionAuthData,
                ) = ConnectionResult.Denied(reason)
            },
        )

        handover(SessionStore()).restoreAndResume(serialized = null)

        verify(player).kick(reason)
        verify(eventBroadcaster, never()).broadcast(any())
    }

    @Test
    fun `player is kicked when the authorization fails`() = runTest {
        val player = mock<Player>()
        whenever(player.uniqueId).thenReturn(UUID.randomUUID())
        whenever(player.isOnline).thenReturn(true)
        whenever(player.address).thenReturn(InetSocketAddress(InetAddress.getLoopbackAddress(), 25565))
        whenever(server.onlinePlayers).thenReturn(listOf(player))
        whenever(connectionRepository.auth(any(), anyOrNull())).thenThrow(IllegalStateException("API down"))

        handover(SessionStore()).restoreAndResume(serialized = null)

        verify(player).kick(l10n.connection.errorUnableToAuthConnection)
    }

    @Test
    fun `session of a player who left during the swap ends`() = runTest {
        val uuid = UUID.randomUUID()
        val oldStore = SessionStore()
        oldStore.mutate { it.copy(players = mapOf(uuid to validSession.copy(entityId = 1))) }
        val exported = handover(oldStore).export()
        val location = mock<Location>()
        val offlinePlayer = mock<OfflinePlayer>()
        whenever(offlinePlayer.location).thenReturn(location)
        whenever(server.getOfflinePlayer(uuid)).thenReturn(offlinePlayer)
        whenever(server.onlinePlayers).thenReturn(emptyList())
        val newStore = SessionStore()

        handover(newStore).restoreAndResume(exported)

        verify(connectionRepository).end(uuid = uuid, sessionSeconds = 60, location = location)
        assertTrue(newStore.state.players.isEmpty())
        verify(eventBroadcaster, never()).broadcast(any())
    }

    @Test
    fun `a player who logs in during the swap keeps their session until they join`() = runTest {
        val uuid = UUID.randomUUID()
        val oldStore = SessionStore()
        // The old engine authorized the player, but the player did not join yet.
        oldStore.mutate { it.copy(players = mapOf(uuid to validSession.copy(entityId = null))) }
        whenever(server.onlinePlayers).thenReturn(emptyList())
        val newStore = SessionStore()

        handover(newStore).restoreAndResume(handover(oldStore).export())

        assertEquals(validSession, newStore.state.players[uuid])
        verifyNoInteractions(connectionRepository)
    }

    @Test
    fun `only a player who joined during the swap gets the work of a join`() = runTest {
        val joinedBefore = UUID.randomUUID()
        val joinedDuringSwap = UUID.randomUUID()
        val oldStore = SessionStore()
        oldStore.mutate {
            it.copy(
                players = mapOf(
                    joinedBefore to validSession.copy(entityId = 1),
                    joinedDuringSwap to validSession.copy(entityId = null),
                ),
            )
        }
        val players = listOf(joinedBefore, joinedDuringSwap).map { uuid ->
            mock<Player>().also {
                whenever(it.uniqueId).thenReturn(uuid)
                whenever(it.isOnline).thenReturn(true)
            }
        }
        whenever(server.onlinePlayers).thenReturn(players)

        handover(SessionStore()).restoreAndResume(handover(oldStore).export())

        assertEquals(listOf(joinedDuringSwap), missedJoins)
    }

    @Test
    fun `the session of a login that did not complete is removed`() = runTest {
        val uuid = UUID.randomUUID()
        val oldStore = SessionStore()
        val abandoned = validSession.copy(connectedAt = time.now().minusMinutes(5))
        oldStore.mutate { it.copy(players = mapOf(uuid to abandoned)) }
        whenever(server.onlinePlayers).thenReturn(emptyList())
        val newStore = SessionStore()

        handover(newStore).restoreAndResume(handover(oldStore).export())

        assertTrue(newStore.state.players.isEmpty())
        // The player did not join, thus PCB has no session to end.
        verifyNoInteractions(connectionRepository)
    }

    @Test
    fun `a session that ended while the engine started does not end again`() = runTest {
        val uuid = UUID.randomUUID()
        val oldStore = SessionStore()
        oldStore.mutate { it.copy(players = mapOf(uuid to validSession.copy(entityId = 1))) }
        whenever(server.onlinePlayers).thenReturn(emptyList())
        val newStore = SessionStore()
        val handover = handover(newStore)

        handover.restore(handover(oldStore).export())
        // The quit listener of the new engine ends the session.
        newStore.mutate { it.copy(players = it.players - uuid) }
        handover.resume()

        verifyNoInteractions(connectionRepository)
        assertTrue(newStore.state.players.isEmpty())
    }

    @Test
    fun `resume actions run for each online player after the session continues`() = runTest {
        val uuid = UUID.randomUUID()
        val oldStore = SessionStore()
        oldStore.mutate { it.copy(players = mapOf(uuid to validSession)) }
        val player = mock<Player>()
        whenever(player.uniqueId).thenReturn(uuid)
        whenever(player.isOnline).thenReturn(true)
        whenever(server.onlinePlayers).thenReturn(listOf(player))
        val newStore = SessionStore()

        handover(newStore).restoreAndResume(handover(oldStore).export())

        assertEquals(listOf(uuid), resumed)
    }

    @Test
    fun `resume actions do not run for a player who was kicked`() = runTest {
        val player = mock<Player>()
        whenever(player.uniqueId).thenReturn(UUID.randomUUID())
        whenever(player.address).thenReturn(InetSocketAddress(InetAddress.getLoopbackAddress(), 25565))
        whenever(player.isOnline).thenReturn(false)
        whenever(server.onlinePlayers).thenReturn(listOf(player))
        whenever(connectionRepository.auth(any(), anyOrNull())).thenThrow(IllegalStateException("API down"))

        handover(SessionStore()).restoreAndResume(serialized = null)

        verify(player).kick(l10n.connection.errorUnableToAuthConnection)
        assertTrue(resumed.isEmpty())
    }

    @Test
    fun `the entity of a session survives the handover`() = runTest {
        val uuid = UUID.randomUUID()
        val oldStore = SessionStore()
        oldStore.mutate { it.copy(players = mapOf(uuid to validSession.copy(entityId = 7))) }
        val player = mock<Player>()
        whenever(player.uniqueId).thenReturn(uuid)
        // The player quits during the resume. Only the handover knows the entity.
        whenever(player.isOnline).thenReturn(false)
        whenever(server.onlinePlayers).thenReturn(listOf(player))
        val newStore = SessionStore()

        handover(newStore).restoreAndResume(handover(oldStore).export())

        assertEquals(7, newStore.state.players[uuid]?.entityId)
    }

    @Test
    fun `a session without an entity gets the entity of the online player`() = runTest {
        val uuid = UUID.randomUUID()
        val oldStore = SessionStore()
        oldStore.mutate { it.copy(players = mapOf(uuid to validSession)) }
        val player = mock<Player>()
        whenever(player.uniqueId).thenReturn(uuid)
        whenever(player.entityId).thenReturn(7)
        whenever(player.isOnline).thenReturn(true)
        whenever(server.onlinePlayers).thenReturn(listOf(player))
        val newStore = SessionStore()

        handover(newStore).restoreAndResume(handover(oldStore).export())

        assertEquals(7, newStore.state.players[uuid]?.entityId)
    }

    @Test
    fun `failures for some players do not prevent the resume of other players`() = runTest {
        val departed = UUID.randomUUID()
        val denied = UUID.randomUUID()
        val continuing = UUID.randomUUID()
        val oldStore = SessionStore()
        oldStore.mutate { it.copy(players = mapOf(departed to validSession.copy(entityId = 1), continuing to validSession)) }
        val location = mock<Location>()
        val offlinePlayer = mock<OfflinePlayer>()
        whenever(offlinePlayer.location).thenReturn(location)
        whenever(server.getOfflinePlayer(departed)).thenReturn(offlinePlayer)
        whenever(connectionRepository.end(departed, 60, location)).thenThrow(IllegalStateException("API down"))
        val deniedPlayer = mock<Player>()
        whenever(deniedPlayer.uniqueId).thenReturn(denied)
        whenever(deniedPlayer.address).thenReturn(InetSocketAddress(InetAddress.getLoopbackAddress(), 25565))
        whenever(connectionRepository.auth(any(), anyOrNull())).thenThrow(IllegalStateException("API down"))
        val continuingPlayer = mock<Player>()
        whenever(continuingPlayer.uniqueId).thenReturn(continuing)
        whenever(continuingPlayer.isOnline).thenReturn(true)
        whenever(server.onlinePlayers).thenReturn(listOf(deniedPlayer, continuingPlayer))
        val newStore = SessionStore()

        handover(newStore).restoreAndResume(handover(oldStore).export())

        assertEquals(setOf(continuing), newStore.state.players.keys)
        assertEquals(listOf(continuing), resumed)
        verify(deniedPlayer).kick(any())
    }

    /**
     * No engine is active until the resume completes.
     */
    @Test
    fun `a PCB API that does not respond does not delay the engine, and the player gets their session later`() = runBlocking {
        val departed = UUID.randomUUID()
        val oldStore = SessionStore()
        oldStore.mutate { it.copy(players = mapOf(departed to validSession.copy(entityId = 1))) }
        val offlinePlayer = mock<OfflinePlayer>()
        whenever(offlinePlayer.location).thenReturn(mock<Location>())
        whenever(server.getOfflinePlayer(departed)).thenReturn(offlinePlayer)
        val unknown = UUID.randomUUID()
        val player = mock<Player>()
        whenever(player.uniqueId).thenReturn(unknown)
        whenever(player.isOnline).thenReturn(true)
        whenever(player.address).thenReturn(InetSocketAddress(InetAddress.getLoopbackAddress(), 25565))
        whenever(server.onlinePlayers).thenReturn(listOf(player))
        val pcbResponds = CompletableDeferred<Unit>()
        connectionRepository.stub {
            onBlocking { end(any(), any(), any()) } doSuspendableAnswer { pcbResponds.await() }
            onBlocking { auth(any(), anyOrNull()) } doSuspendableAnswer {
                pcbResponds.await()
                MinecraftConnectionAuthData(bans = null, player = null)
            }
        }
        val handover = handover(SessionStore())
        handover.restore(handover(oldStore).export())

        withTimeout(5.seconds) { handover.resume() }

        assertTrue(resumed.isEmpty())
        pcbResponds.complete(Unit)
        launched.joinAll()
        verify(eventBroadcaster).broadcast(any<ConnectionPermittedEvent>())
        assertEquals(listOf(unknown), resumed)
    }
}
