package com.projectcitybuild.pcbridge.runtime.features

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionAuthData
import com.projectcitybuild.pcbridge.platform.paper.commands.BrigadierCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.command
import com.projectcitybuild.pcbridge.platform.paper.listeners.SpigotListenerRegistry
import com.projectcitybuild.pcbridge.runtime.connection.middleware.ConnectionMiddleware
import com.projectcitybuild.pcbridge.runtime.connection.middleware.ConnectionMiddlewareChain
import com.projectcitybuild.pcbridge.runtime.connection.middleware.ConnectionResult
import com.projectcitybuild.pcbridge.runtime.tablist.TabPlaceholders
import kotlinx.coroutines.test.runTest
import net.kyori.adventure.text.Component
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.net.InetAddress
import java.util.UUID

class PaperFeatureRegistrationTest {
    @Test
    fun `root commands are in feature name order and group utility commands under pcbridge`() {
        val application =
            koinApplication {
                modules(
                    module {
                        paperFeature("warps") {
                            commands(TestCommand("warp"))
                            utilityCommands(TestCommand("outbox"))
                        }
                        paperFeature("homes") {
                            commands(TestCommand("home"))
                        }
                    },
                )
            }
        val registrar = registrar()

        val commands = registrar.rootCommands(application.koin.getAll<PaperFeatureRegistration>())

        assertEquals(listOf("home", "warp", "pcbridge"), commands.map { it.literal().literal })
        assertEquals(listOf("outbox"), commands.last().literal().children.map { it.name })

        application.close()
    }

    @Test
    fun `root commands do not include pcbridge without utility commands`() {
        val application =
            koinApplication {
                modules(
                    module {
                        paperFeature("homes") {
                            commands(TestCommand("home"))
                        }
                    },
                )
            }
        val registrar = registrar()

        val commands = registrar.rootCommands(application.koin.getAll<PaperFeatureRegistration>())

        assertEquals(listOf("home"), commands.map { it.literal().literal })

        application.close()
    }

    @Test
    fun `connection middleware runs by priority across features until unregistered`() = runTest {
        val application = koinApplication {
            modules(
                module {
                    paperFeature("a-maintenance") { connectionMiddleware(DenyingMiddleware("maintenance"), priority = 200) }
                    paperFeature("b-bans") { connectionMiddleware(DenyingMiddleware("banned"), priority = 100) }
                },
            )
        }
        val chain = ConnectionMiddlewareChain()
        val registrar = registrar(chain)

        registrar.register(application.koin.getAll<PaperFeatureRegistration>())

        assertEquals(ConnectionResult.Denied(Component.text("banned")), chain.authorize())

        registrar.unregister()

        assertEquals(ConnectionResult.Allowed, chain.authorize())
        application.close()
    }

    @Test
    fun `failed registration removes the hooks that it registered`() = runTest {
        val application = koinApplication {
            modules(
                module {
                    paperFeature("bans") { connectionMiddleware(DenyingMiddleware("banned"), priority = 100) }
                },
            )
        }
        val failure = IllegalStateException("registration failed")
        val tabPlaceholders = mock<TabPlaceholders>()
        whenever(tabPlaceholders.players()).thenThrow(failure)
        val listenerRegistry = mock<SpigotListenerRegistry>()
        val chain = ConnectionMiddlewareChain()
        val registrar = registrar(chain, tabPlaceholders, listenerRegistry)

        val thrown = assertThrows<IllegalStateException> {
            registrar.register(application.koin.getAll<PaperFeatureRegistration>())
        }

        assertSame(failure, thrown)
        assertEquals(ConnectionResult.Allowed, chain.authorize())
        verify(listenerRegistry).unregisterAll()
        application.close()
    }

    private fun registrar(
        chain: ConnectionMiddlewareChain = ConnectionMiddlewareChain(),
        tabPlaceholders: TabPlaceholders = mock(),
        listenerRegistry: SpigotListenerRegistry = mock(),
    ) = PaperFeatureRegistrar(
        listenerRegistry = listenerRegistry,
        connectionMiddlewareChain = chain,
        chatDecoratorChain = mock(),
        serverListingDecoratorChain = mock(),
        tabPlaceholders = tabPlaceholders,
    )

    private suspend fun ConnectionMiddlewareChain.authorize() = pipe(
        UUID.randomUUID(),
        InetAddress.getLoopbackAddress(),
        MinecraftConnectionAuthData(bans = null, player = null),
    )

    private class DenyingMiddleware(
        private val reason: String,
    ) : ConnectionMiddleware {
        override suspend fun handle(
            uuid: UUID,
            ip: InetAddress,
            authorization: MinecraftConnectionAuthData,
        ) = ConnectionResult.Denied(Component.text(reason))
    }

    private class TestCommand(
        name: String,
    ) : BrigadierCommand {
        override val builder = command(name)
    }
}
