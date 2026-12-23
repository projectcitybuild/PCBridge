package com.projectcitybuild.pcbridge.app.paperplugin

import com.github.shynixn.mccoroutine.bukkit.SuspendingJavaPlugin
import com.projectcitybuild.pcbridge.app.engineapi.EngineHost
import com.projectcitybuild.pcbridge.app.paperplugin.commands.CommandMirror
import com.projectcitybuild.pcbridge.app.paperplugin.commands.HotReloadCommand
import com.projectcitybuild.pcbridge.app.paperplugin.commands.MirroredCommand
import com.projectcitybuild.pcbridge.app.paperplugin.coroutines.MainThreadDispatcher
import com.projectcitybuild.pcbridge.app.paperplugin.coroutines.TrackingMCCoroutine
import com.projectcitybuild.pcbridge.app.paperplugin.engine.BukkitEngineServerHooks
import com.projectcitybuild.pcbridge.app.paperplugin.engine.EngineClassLoader
import com.projectcitybuild.pcbridge.app.paperplugin.engine.EngineConnectionGuard
import com.projectcitybuild.pcbridge.app.paperplugin.engine.EngineRuntime
import com.projectcitybuild.pcbridge.app.paperplugin.engine.JarEngineProvider
import com.projectcitybuild.pcbridge.app.paperplugin.engine.RetainedResourceStore
import io.papermc.paper.command.brigadier.Commands
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.bukkit.plugin.java.JavaPlugin
import java.util.logging.Level

/**
 * The loader plugin. It loads the PCBridge engine JAR from
 * `plugins/PCBridge/engine`, and can replace it while the server runs.
 */
class Plugin : SuspendingJavaPlugin() {
    private var runtime: EngineRuntime? = null
    private var loaderScope: CoroutineScope? = null

    init {
        TrackingMCCoroutine.install()
    }

    override suspend fun onEnableAsync() {
        printLogo()

        val scope = CoroutineScope(
            SupervisorJob() +
                MainThreadDispatcher(this) +
                CoroutineName("pcbridge-loader"),
        )
        val plugin = this
        val retainedResourceStore = RetainedResourceStore(logger)
        var runtimeReference: EngineRuntime? = null
        val connectionGuard = EngineConnectionGuard(
            isEngineActive = { runtimeReference?.isEngineActive ?: false },
        )
        val runtime = EngineRuntime(
            provider = JarEngineProvider(
                directory = dataFolder.toPath().resolve("engine"),
                host = object : EngineHost {
                    override val plugin: JavaPlugin = plugin
                    override val retainedResources = retainedResourceStore
                    override val isRollback = false
                },
                parentClassLoader = javaClass.classLoader,
                logger = logger,
            ),
            mirror = CommandMirror(
                isEngineClass = { it.classLoader is EngineClassLoader },
                unavailableMessage = LoaderMessages::engineUnavailable,
            ),
            serverHooks = BukkitEngineServerHooks(this, loaderListeners = setOf(connectionGuard)),
            retainedResources = retainedResourceStore,
            logger = logger,
        )
        runtimeReference = runtime
        val hotReloadCommand = HotReloadCommand(this, scope, runtime)
        server.pluginManager.registerEvents(connectionGuard, this)

        try {
            runtime.enable { commands -> registerCommands(commands, hotReloadCommand) }
            this.runtime = runtime
            loaderScope = scope
        } catch (failure: Throwable) {
            scope.cancel()
            logger.log(Level.SEVERE, "Failed to start", failure)
            try {
                server.pluginManager.disablePlugin(this)
            } catch (disableFailure: Throwable) {
                failure.addSuppressed(disableFailure)
            }
            throw failure
        }
    }

    override suspend fun onDisableAsync() {
        loaderScope?.cancel()
        loaderScope = null
        try {
            runtime?.disable()
        } finally {
            runtime = null
            logger.info("Goodbye")
        }
    }

    /**
     * Registers the command copies, and adds the hot reload command to the
     * `/pcbridge` root command.
     */
    private fun registerCommands(
        commands: List<MirroredCommand>,
        hotReloadCommand: HotReloadCommand,
    ) {
        val hotReloadNode = hotReloadCommand.node()
        val root = commands.firstOrNull { it.node.literal == ROOT_COMMAND }
        val allCommands = if (root == null) {
            commands + MirroredCommand(
                node = Commands.literal(ROOT_COMMAND).then(hotReloadNode).build(),
                description = "Manages PCBridge",
            )
        } else {
            check(root.node.getChild(HotReloadCommand.NAME) == null) {
                "The engine must not declare /$ROOT_COMMAND ${HotReloadCommand.NAME}: the loader owns it"
            }
            root.node.addChild(hotReloadNode)
            commands
        }

        lifecycleManager.registerEventHandler(LifecycleEvents.COMMANDS) { event ->
            allCommands.forEach { event.registrar().register(it.node, it.description) }
        }
    }

    private fun printLogo() = logo
        .split("\n")
        .forEach(logger::info)

    private companion object {
        const val ROOT_COMMAND = "pcbridge"
    }
}

private val logo =
    """
    
    ██████╗  ██████╗██████╗ ██████╗ ██╗██████╗  ██████╗ ███████╗
    ██╔══██╗██╔════╝██╔══██╗██╔══██╗██║██╔══██╗██╔════╝ ██╔════╝
    ██████╔╝██║     ██████╔╝██████╔╝██║██║  ██║██║  ███╗█████╗  
    ██╔═══╝ ██║     ██╔══██╗██╔══██╗██║██║  ██║██║   ██║██╔══╝  
    ██║     ╚██████╗██████╔╝██║  ██║██║██████╔╝╚██████╔╝███████╗
    ╚═╝      ╚═════╝╚═════╝ ╚═╝  ╚═╝╚═╝╚═════╝  ╚═════╝ ╚══════╝
    
    """.trimIndent()
