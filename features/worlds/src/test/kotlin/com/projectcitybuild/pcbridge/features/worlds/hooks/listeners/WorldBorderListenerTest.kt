package com.projectcitybuild.pcbridge.features.worlds.hooks.listeners

import com.projectcitybuild.pcbridge.core.l10n.l10n
import com.projectcitybuild.pcbridge.features.worlds.domain.data.WorldBorder
import com.projectcitybuild.pcbridge.features.worlds.domain.repositories.WorldBorderRepository
import com.projectcitybuild.pcbridge.features.worlds.domain.services.WorldBorderService
import com.projectcitybuild.pcbridge.platform.paper.events.SpigotEventBroadcaster
import com.projectcitybuild.pcbridge.platform.paper.teleportation.PlayerTeleporter
import com.projectcitybuild.pcbridge.platform.paper.teleportation.SafeYLocationFinder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.bukkit.Location
import org.bukkit.Server
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.entity.Animals
import org.bukkit.entity.Creature
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.entity.Projectile
import org.bukkit.entity.Vehicle
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockExplodeEvent
import org.bukkit.event.block.BlockFromToEvent
import org.bukkit.event.block.BlockPistonExtendEvent
import org.bukkit.event.block.BlockPistonRetractEvent
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.event.entity.CreatureSpawnEvent
import org.bukkit.event.entity.EntityExplodeEvent
import org.bukkit.event.entity.EntityTeleportEvent
import org.bukkit.event.entity.ProjectileHitEvent
import org.bukkit.event.entity.ProjectileLaunchEvent
import org.bukkit.event.player.PlayerBucketEmptyEvent
import org.bukkit.event.player.PlayerBucketFillEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerMoveEvent
import org.bukkit.event.player.PlayerRespawnEvent
import org.bukkit.event.player.PlayerTeleportEvent
import org.bukkit.event.vehicle.VehicleMoveEvent
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.kotlin.any
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.util.UUID

class WorldBorderListenerTest {
    private val world = mock(World::class.java).also {
        whenever(it.uid).thenReturn(UUID.randomUUID())
    }
    private val borderRepository = mock(WorldBorderRepository::class.java)
    private val borderService = mock(WorldBorderService::class.java)
    private val safeYLocationFinder = mock(SafeYLocationFinder::class.java).also {
        whenever(it.findYAboveTerrain(any(), any(), any(), any())).thenAnswer { call -> call.getArgument<Double>(2) }
    }
    private val listener = WorldBorderListener(borderRepository, borderService, safeYLocationFinder)
    private val border = WorldBorder.Circle(
        centerX = 0.0,
        centerZ = 0.0,
        radius = 10.0,
    )

    @Test
    fun `moves a player who joins outside the border back inside`() = runTest {
        val server = mock(Server::class.java)
        val teleporter = mock(PlayerTeleporter::class.java)
        val player = mock(Player::class.java)
        var location = Location(world, 50.0, 64.0, 0.0)
        whenever(borderRepository.get(world)).thenReturn(border)
        whenever(server.getWorld(world.uid)).thenReturn(world)
        whenever(player.world).thenReturn(world)
        whenever(player.isOnline).thenReturn(true)
        whenever(player.location).thenAnswer { location }
        whenever(teleporter.moveValidated(any(), any(), any(), any(), any())).thenAnswer {
            location = it.getArgument(1)
        }
        val listener = WorldBorderListener(
            borderRepository,
            WorldBorderService(
                server,
                borderRepository,
                mock(SpigotEventBroadcaster::class.java),
                teleporter,
                Dispatchers.Unconfined,
            ),
            safeYLocationFinder,
        )
        val event = mock(PlayerJoinEvent::class.java)
        whenever(event.player).thenReturn(player)

        listener.onPlayerJoin(event)

        assertTrue(border.geometry.contains(location.x, location.z), "The player is still at $location")
    }

    @Test
    fun `clamps player movement to the configured border`() {
        whenever(borderRepository.get(world)).thenReturn(border)

        val player = mock(Player::class.java)
        whenever(player.uniqueId).thenReturn(UUID.randomUUID())

        val event = PlayerMoveEvent(
            player,
            Location(world, 9.0, 64.0, 0.0),
            Location(world, 12.0, 73.0, 0.0),
        )

        listener.onPlayerMove(event)

        assertEquals(10.0 - 0.3 * kotlin.math.sqrt(2.0), requireNotNull(event.to).x, 1e-9)
        assertEquals(73.0, event.to?.y)
        verify(player).sendMessage(l10n.worlds.borderReached)
    }

    @Test
    fun `does not move a player outside the border who only moves vertically`() {
        whenever(borderRepository.get(world)).thenReturn(border)
        val player = mock(Player::class.java)
        val destination = Location(world, 12.0, 65.0, 0.0)
        val event = PlayerMoveEvent(player, Location(world, 12.0, 64.0, 0.0), destination)

        listener.onPlayerMove(event)

        assertEquals(destination, event.to)
        verify(player, never()).sendMessage(l10n.worlds.borderReached)
    }

    @Test
    fun `does not restrict activity inside the border`() {
        whenever(borderRepository.get(world)).thenReturn(border)
        val player = mock(Player::class.java)
        val block = mock(Block::class.java)
        whenever(block.world).thenReturn(world)
        whenever(block.x).thenReturn(5)
        whenever(block.z).thenReturn(-5)
        val creature = mock(Creature::class.java)
        whenever(creature.location).thenReturn(Location(world, 5.0, 64.0, -5.0))
        val destination = Location(world, 5.0, 64.0, -5.0)
        val move = PlayerMoveEvent(player, Location(world, 4.0, 64.0, -5.0), destination)
        val spawn = CreatureSpawnEvent(creature, CreatureSpawnEvent.SpawnReason.NATURAL)
        val blockBreak = BlockBreakEvent(block, player)
        val blockPlace = mock(BlockPlaceEvent::class.java)
        whenever(blockPlace.blockPlaced).thenReturn(block)
        val flow = mock(BlockFromToEvent::class.java)
        whenever(flow.block).thenReturn(block)
        whenever(flow.toBlock).thenReturn(block)

        listener.onPlayerMove(move)
        listener.onEntitySpawn(spawn)
        listener.onBlockBreak(blockBreak)
        listener.onBlockPlace(blockPlace)
        listener.onFluidFlow(flow)

        assertEquals(destination, move.to)
        assertFalse(spawn.isCancelled)
        assertFalse(blockBreak.isCancelled)
        verify(blockPlace, never()).isCancelled = true
        verify(flow, never()).isCancelled = true
    }

    @Test
    fun `clamps teleport events against a square border`() {
        whenever(borderRepository.get(world)).thenReturn(WorldBorder.Square(0.0, 0.0, 10.0))
        val player = mock(Player::class.java)
        whenever(player.uniqueId).thenReturn(UUID.randomUUID())
        val event = PlayerTeleportEvent(
            player,
            Location(world, 9.0, 64.0, 0.0),
            Location(world, 12.0, 64.0, 0.0),
            PlayerTeleportEvent.TeleportCause.PLUGIN,
        )

        listener.onPlayerTeleport(event)
        assertEquals(9.7, event.to?.x)
        assertEquals(64.0, event.to?.y)
    }

    @Test
    fun `moves a clamped teleport up out of terrain`() {
        whenever(borderRepository.get(world)).thenReturn(border)
        whenever(safeYLocationFinder.findYAboveTerrain(any(), any(), any(), any())).thenReturn(90.0)
        val player = mock(Player::class.java)
        whenever(player.uniqueId).thenReturn(UUID.randomUUID())
        val event = PlayerTeleportEvent(
            player,
            Location(world, 0.0, 64.0, 0.0),
            Location(world, 50.0, 64.0, 0.0),
            PlayerTeleportEvent.TeleportCause.COMMAND,
        )

        listener.onPlayerTeleport(event)

        assertEquals(90.0, event.to.y)
        assertTrue(border.geometry.contains(event.to.x, event.to.z))
    }

    @Test
    fun `clamps respawn location without changing y`() {
        whenever(borderRepository.get(world)).thenReturn(border)
        val event = mock(PlayerRespawnEvent::class.java)
        whenever(event.respawnLocation).thenReturn(Location(world, 12.0, 64.0, 0.0))

        listener.onPlayerRespawn(event)

        val destination = org.mockito.kotlin.argumentCaptor<Location>()
        verify(event).setRespawnLocation(destination.capture())
        assertEquals(64.0, destination.firstValue.y)
        assertTrue(border.geometry.contains(destination.firstValue.x, destination.firstValue.z))
    }

    @Test
    fun `throttles border feedback while the player keeps pushing against the border`() {
        val player = mock(Player::class.java)
        whenever(player.uniqueId).thenReturn(UUID.randomUUID())
        whenever(borderRepository.get(world)).thenReturn(border)
        val firstAttempt = PlayerMoveEvent(
            player,
            Location(world, 9.0, 64.0, 0.0),
            Location(world, 12.0, 64.0, 0.0),
        )
        val repeatedAttempt = PlayerMoveEvent(
            player,
            Location(world, 9.7, 64.0, 0.0),
            Location(world, 12.0, 64.0, 0.0),
        )

        listener.onPlayerMove(firstAttempt)
        listener.onPlayerMove(repeatedAttempt)

        verify(player, times(1)).sendMessage(l10n.worlds.borderReached)
    }

    @Test
    fun `cancels creature spawns outside the configured border`() {
        whenever(borderRepository.get(world)).thenReturn(border)
        val creature = mock(Creature::class.java)
        whenever(creature.location).thenReturn(Location(world, 10.1, 64.0, 0.0))
        val event = CreatureSpawnEvent(
            creature,
            CreatureSpawnEvent.SpawnReason.NATURAL,
        )

        listener.onEntitySpawn(event)

        assertTrue(event.isCancelled)
    }

    @Test
    fun `cancels block placement outside the configured border`() {
        whenever(borderRepository.get(world)).thenReturn(border)
        val block = mock(Block::class.java)
        whenever(block.world).thenReturn(world)
        whenever(block.x).thenReturn(11)
        whenever(block.z).thenReturn(0)
        val event = mock(BlockPlaceEvent::class.java)
        whenever(event.blockPlaced).thenReturn(block)

        listener.onBlockPlace(event)

        verify(event).setCancelled(true)
    }

    @Test
    fun `cancels block breaking outside the configured border`() {
        whenever(borderRepository.get(world)).thenReturn(border)
        val block = mock(Block::class.java)
        whenever(block.world).thenReturn(world)
        whenever(block.x).thenReturn(11)
        whenever(block.z).thenReturn(0)
        val event = BlockBreakEvent(block, mock(Player::class.java))

        listener.onBlockBreak(event)

        assertTrue(event.isCancelled)
    }

    @Test
    fun `cancels bucket fill and empty outside the configured border`() {
        whenever(borderRepository.get(world)).thenReturn(border)
        val block = mock(Block::class.java)
        whenever(block.world).thenReturn(world)
        whenever(block.x).thenReturn(11)
        whenever(block.z).thenReturn(0)
        val fillEvent = mock(PlayerBucketFillEvent::class.java)
        val emptyEvent = mock(PlayerBucketEmptyEvent::class.java)
        whenever(fillEvent.block).thenReturn(block)
        whenever(emptyEvent.block).thenReturn(block)

        listener.onBucketFill(fillEvent)
        listener.onBucketEmpty(emptyEvent)

        verify(fillEvent).setCancelled(true)
        verify(emptyEvent).setCancelled(true)
    }

    @Test
    fun `cancels fluid flow that crosses the configured border`() {
        whenever(borderRepository.get(world)).thenReturn(border)
        val source = mock(Block::class.java)
        val destination = mock(Block::class.java)
        whenever(source.world).thenReturn(world)
        whenever(source.x).thenReturn(9)
        whenever(source.z).thenReturn(0)
        whenever(destination.world).thenReturn(world)
        whenever(destination.x).thenReturn(10)
        whenever(destination.z).thenReturn(0)
        val event = mock(BlockFromToEvent::class.java)
        whenever(event.block).thenReturn(source)
        whenever(event.toBlock).thenReturn(destination)

        listener.onFluidFlow(event)

        verify(event).setCancelled(true)
    }

    @Test
    fun `cancels piston extension that would move a block outside the configured border`() {
        whenever(borderRepository.get(world)).thenReturn(border)
        val piston = mock(Block::class.java)
        val moved = mock(Block::class.java)
        val destination = mock(Block::class.java)
        whenever(piston.world).thenReturn(world)
        whenever(piston.x).thenReturn(8)
        whenever(piston.z).thenReturn(0)
        whenever(piston.getRelative(BlockFace.EAST)).thenReturn(moved)
        whenever(moved.world).thenReturn(world)
        whenever(moved.x).thenReturn(9)
        whenever(moved.z).thenReturn(0)
        whenever(moved.getRelative(BlockFace.EAST)).thenReturn(destination)
        whenever(destination.world).thenReturn(world)
        whenever(destination.x).thenReturn(10)
        whenever(destination.z).thenReturn(0)
        val event = mock(BlockPistonExtendEvent::class.java)
        whenever(event.block).thenReturn(piston)
        whenever(event.direction).thenReturn(BlockFace.EAST)
        whenever(event.blocks).thenReturn(listOf(moved))

        listener.onPistonExtend(event)

        verify(event).setCancelled(true)
    }

    @Test
    fun `sticky piston can pull a block at the border inwards`() {
        whenever(borderRepository.get(world)).thenReturn(border)
        val piston = blockAt(x = 7)
        val pulled = blockAt(x = 9)
        val destination = blockAt(x = 8)
        val outside = blockAt(x = 10)
        whenever(pulled.getRelative(BlockFace.WEST)).thenReturn(destination)
        whenever(pulled.getRelative(BlockFace.EAST)).thenReturn(outside)

        // For a retraction, Paper gives the direction in which the blocks move
        val event = BlockPistonRetractEvent(piston, listOf(pulled), BlockFace.WEST)
        listener.onPistonRetract(event)

        assertFalse(event.isCancelled)
    }

    @Test
    fun `sticky piston cannot pull a block from outside the border`() {
        whenever(borderRepository.get(world)).thenReturn(border)
        val pulled = blockAt(x = 10)
        val destination = blockAt(x = 9)
        whenever(pulled.getRelative(BlockFace.WEST)).thenReturn(destination)

        val event = BlockPistonRetractEvent(blockAt(x = 8), listOf(pulled), BlockFace.WEST)
        listener.onPistonRetract(event)

        assertTrue(event.isCancelled)
    }

    @Test
    fun `clamps non-player entity teleports to the configured border`() {
        whenever(borderRepository.get(world)).thenReturn(border)
        val entity = mock(Entity::class.java)
        val event = mock(EntityTeleportEvent::class.java)
        whenever(event.entity).thenReturn(entity)
        whenever(event.to).thenReturn(Location(world, 12.0, 64.0, 0.0))
        val destinationCaptor = org.mockito.kotlin.argumentCaptor<Location>()

        listener.onEntityTeleport(event)

        verify(event).setTo(destinationCaptor.capture())
        assertEquals(10.0 - 0.3 * kotlin.math.sqrt(2.0), destinationCaptor.firstValue.x, 1e-9)
    }

    @Test
    fun `does not constrain animal teleports at the border`() {
        whenever(borderRepository.get(world)).thenReturn(border)
        val animal = mock(Animals::class.java)
        val event = mock(EntityTeleportEvent::class.java)
        whenever(event.entity).thenReturn(animal)
        whenever(event.to).thenReturn(Location(world, 12.0, 64.0, 0.0))

        listener.onEntityTeleport(event)

        verify(event, never()).setTo(any())
    }

    @Test
    fun `returns vehicles to the last in-border location`() {
        whenever(borderRepository.get(world)).thenReturn(border)
        val vehicle = mock(Vehicle::class.java)
        val from = Location(world, 9.0, 64.0, 0.0)
        val event = mock(VehicleMoveEvent::class.java)
        whenever(event.vehicle).thenReturn(vehicle)
        whenever(event.from).thenReturn(from)
        whenever(event.to).thenReturn(Location(world, 11.0, 64.0, 0.0))

        listener.onVehicleMove(event)

        verify(vehicle).teleport(from)
    }

    @Test
    fun `cancels projectiles launched outside the configured border`() {
        whenever(borderRepository.get(world)).thenReturn(border)
        val projectile = mock(Projectile::class.java)
        whenever(projectile.location).thenReturn(Location(world, 11.0, 64.0, 0.0))
        val event = mock(ProjectileLaunchEvent::class.java)
        whenever(event.entity).thenReturn(projectile)

        listener.onProjectileLaunch(event)

        verify(event).setCancelled(true)
    }

    @Test
    fun `cancels projectile hits outside the configured border`() {
        whenever(borderRepository.get(world)).thenReturn(border)
        val projectile = mock(Projectile::class.java)
        whenever(projectile.location).thenReturn(Location(world, 11.0, 64.0, 0.0))
        val event = mock(ProjectileHitEvent::class.java)
        whenever(event.entity).thenReturn(projectile)

        listener.onProjectileHit(event)

        verify(event).setCancelled(true)
    }

    @Test
    fun `removes out-of-border blocks from entity explosions`() {
        whenever(borderRepository.get(world)).thenReturn(border)
        val inside = mock(Block::class.java)
        val outside = mock(Block::class.java)
        whenever(inside.world).thenReturn(world)
        whenever(outside.world).thenReturn(world)
        whenever(inside.x).thenReturn(0)
        whenever(inside.z).thenReturn(0)
        whenever(outside.x).thenReturn(11)
        whenever(outside.z).thenReturn(0)
        val blocks = mutableListOf(inside, outside)
        val event = mock(EntityExplodeEvent::class.java)
        whenever(event.location).thenReturn(Location(world, 0.0, 64.0, 0.0))
        whenever(event.blockList()).thenReturn(blocks)

        listener.onEntityExplode(event)

        assertEquals(listOf(inside), blocks)
    }

    @Test
    fun `cancels block explosions originating outside the configured border`() {
        whenever(borderRepository.get(world)).thenReturn(border)
        val origin = mock(Block::class.java)
        whenever(origin.world).thenReturn(world)
        whenever(origin.x).thenReturn(11)
        whenever(origin.z).thenReturn(0)
        val event = mock(BlockExplodeEvent::class.java)
        whenever(event.block).thenReturn(origin)

        listener.onBlockExplode(event)

        verify(event).setCancelled(true)
    }

    private fun blockAt(x: Int) = mock(Block::class.java).also {
        whenever(it.world).thenReturn(world)
        whenever(it.x).thenReturn(x)
        whenever(it.z).thenReturn(0)
    }
}
