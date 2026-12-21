package com.projectcitybuild.pcbridge.runtime.features

import com.projectcitybuild.pcbridge.platform.paper.commands.BrigadierCommand
import com.projectcitybuild.pcbridge.platform.paper.commands.command
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import org.mockito.kotlin.mock

class PaperFeatureRegistrationTest {
    @Test
    fun `feature registrations can coexist in Koin`() {
        val application =
            koinApplication {
                modules(
                    module {
                        paperFeature("first") {}
                        paperFeature("second") {}
                    },
                )
            }

        assertEquals(
            setOf("first", "second"),
            application.koin
                .getAll<PaperFeatureRegistration>()
                .map { it.name }
                .toSet(),
        )

        application.close()
    }

    @Test
    fun `root commands keep feature order and group utility commands under pcbridge`() {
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
        val registrar = PaperFeatureRegistrar(
            listenerRegistry = mock(),
            connectionMiddlewareChain = mock(),
            chatDecoratorChain = mock(),
            serverListingDecoratorChain = mock(),
            tabPlaceholders = mock(),
        )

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
        val registrar = PaperFeatureRegistrar(
            listenerRegistry = mock(),
            connectionMiddlewareChain = mock(),
            chatDecoratorChain = mock(),
            serverListingDecoratorChain = mock(),
            tabPlaceholders = mock(),
        )

        val commands = registrar.rootCommands(application.koin.getAll<PaperFeatureRegistration>())

        assertEquals(listOf("home"), commands.map { it.literal().literal })

        application.close()
    }

    private class TestCommand(
        name: String,
    ) : BrigadierCommand {
        override val builder = command(name)
    }
}
