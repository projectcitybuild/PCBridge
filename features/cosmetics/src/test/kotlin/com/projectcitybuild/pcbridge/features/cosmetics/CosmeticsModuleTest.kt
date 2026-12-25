package com.projectcitybuild.pcbridge.features.cosmetics

import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxDelivery
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxEventHandler
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxStore
import com.projectcitybuild.pcbridge.core.outbox.data.OutboxEvent
import com.projectcitybuild.pcbridge.core.outbox.services.ReliableEventOutbox
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.PCBHttp
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services.LoadoutHttpService
import com.projectcitybuild.pcbridge.features.cosmetics.catalogue.CosmeticCatalogue
import com.projectcitybuild.pcbridge.features.cosmetics.catalogue.cosmeticDefinition
import com.projectcitybuild.pcbridge.features.cosmetics.wardrobe.EquipResult
import com.projectcitybuild.pcbridge.features.cosmetics.wardrobe.Wardrobe
import com.projectcitybuild.pcbridge.runtime.state.data.OwnedCosmetic
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSession
import com.projectcitybuild.pcbridge.runtime.state.data.PlayerSyncedState
import com.projectcitybuild.pcbridge.runtime.state.store.SessionStore
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.time.LocalDateTime
import java.util.UUID
import java.util.logging.Logger

class CosmeticsModuleTest {
    /**
     * The wardrobe, the outbox and the handler refer to each other. No other test
     * makes them together.
     */
    @Test
    fun `a loadout goes from the wardrobe through the outbox to PCB`() = runTest {
        val loadouts = mock<LoadoutHttpService>()
        val http = mock<PCBHttp>()
        whenever(http.loadouts).thenReturn(loadouts)
        val store = mock<OutboxStore>()
        val koin = koinApplication {
            modules(
                cosmeticsModule,
                module {
                    single { SessionStore() }
                    single { http }
                    single {
                        ReliableEventOutbox(
                            store = store,
                            handlers = getAll<OutboxEventHandler>().associateBy { it.eventType },
                            logger = Logger.getAnonymousLogger(),
                        )
                    }
                },
            )
        }.koin
        koin.get<CosmeticCatalogue>().update(listOf(cosmeticDefinition("pet.cat", """{"mob": "cat"}""")))
        val player = UUID.randomUUID()
        val synced = PlayerSyncedState.Valid(cosmetics = listOf(OwnedCosmetic("pet.cat")))
        koin.get<SessionStore>().mutate { it.copy(players = mapOf(player to PlayerSession(synced, LocalDateTime.MIN))) }

        assertEquals(EquipResult.EQUIPPED, koin.get<Wardrobe>().equip(player, "pet.cat"))

        val event = argumentCaptor<OutboxEvent>()
        verify(store).enqueue(event.capture())
        assertEquals(OutboxDelivery.Delivered, koin.get<OutboxEventHandler>().deliver(event.firstValue))
        verify(loadouts).save(eq(player), eq(listOf("pet.cat")), any())
        koin.close()
    }
}
