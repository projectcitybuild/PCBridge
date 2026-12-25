package com.projectcitybuild.pcbridge.runtime

import com.github.shynixn.mccoroutine.bukkit.launch
import com.github.shynixn.mccoroutine.bukkit.minecraftDispatcher
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.PCBHttp
import com.projectcitybuild.pcbridge.runtime.chat.ChatForwarder
import com.projectcitybuild.pcbridge.runtime.chat.decorators.ChatDecoratorChain
import com.projectcitybuild.pcbridge.runtime.chat.listeners.AsyncChatListener
import com.projectcitybuild.pcbridge.runtime.connection.ConnectionAuthorizer
import com.projectcitybuild.pcbridge.runtime.connection.ConnectionLifecycleService
import com.projectcitybuild.pcbridge.runtime.connection.ConnectionPreAuthorizationCheck
import com.projectcitybuild.pcbridge.runtime.connection.ConnectionReauthorizer
import com.projectcitybuild.pcbridge.runtime.connection.ConnectionRepository
import com.projectcitybuild.pcbridge.runtime.connection.OnlinePlayersReporter
import com.projectcitybuild.pcbridge.runtime.connection.SyncPlayer
import com.projectcitybuild.pcbridge.runtime.connection.listeners.AuthorizeConnectionListener
import com.projectcitybuild.pcbridge.runtime.connection.listeners.EndConnectionListener
import com.projectcitybuild.pcbridge.runtime.connection.listeners.PlayerStateListener
import com.projectcitybuild.pcbridge.runtime.connection.listeners.StartConnectionListener
import com.projectcitybuild.pcbridge.runtime.connection.middleware.ConnectionMiddlewareChain
import com.projectcitybuild.pcbridge.runtime.exceptions.listeners.CoroutineExceptionListener
import com.projectcitybuild.pcbridge.runtime.features.PaperFeatureRegistrar
import com.projectcitybuild.pcbridge.runtime.features.paperFeature
import com.projectcitybuild.pcbridge.runtime.integrations.PaperIntegrationRegistrar
import com.projectcitybuild.pcbridge.runtime.lifecycle.BackgroundService
import com.projectcitybuild.pcbridge.runtime.lifecycle.LateAuthorizationAction
import com.projectcitybuild.pcbridge.runtime.lifecycle.MissedJoinAction
import com.projectcitybuild.pcbridge.runtime.lifecycle.OnlinePlayerResumeAction
import com.projectcitybuild.pcbridge.runtime.lifecycle.PlayerDataRefreshAction
import com.projectcitybuild.pcbridge.runtime.lifecycle.ShutdownAction
import com.projectcitybuild.pcbridge.runtime.permissions.Permissions
import com.projectcitybuild.pcbridge.runtime.playername.DisplayNameRenderer
import com.projectcitybuild.pcbridge.runtime.playername.PlayerNameStyler
import com.projectcitybuild.pcbridge.runtime.serverevents.ServerEventHandler
import com.projectcitybuild.pcbridge.runtime.serverevents.ServerEventPoller
import com.projectcitybuild.pcbridge.runtime.serverlist.decorators.ServerListingDecoratorChain
import com.projectcitybuild.pcbridge.runtime.serverlist.listeners.ServerListPingListener
import com.projectcitybuild.pcbridge.runtime.state.handover.SessionHandover
import com.projectcitybuild.pcbridge.runtime.state.store.StoreAutosave
import com.projectcitybuild.pcbridge.runtime.tablist.PlayerPingUpdater
import com.projectcitybuild.pcbridge.runtime.tablist.TabPlaceholders
import com.projectcitybuild.pcbridge.runtime.tablist.TabRenderer
import com.projectcitybuild.pcbridge.runtime.tablist.TabResumeAction
import com.projectcitybuild.pcbridge.runtime.tablist.listeners.TabListeners
import com.projectcitybuild.pcbridge.runtime.tablist.placeholders.MaxPlayerCountPlaceholder
import com.projectcitybuild.pcbridge.runtime.tablist.placeholders.OnlinePlayerCountPlaceholder
import com.projectcitybuild.pcbridge.runtime.tablist.placeholders.PlayerNamePlaceholder
import com.projectcitybuild.pcbridge.runtime.tablist.placeholders.PlayerPingPlaceholder
import com.projectcitybuild.pcbridge.runtime.tablist.placeholders.PlayerWorldPlaceholder
import org.bukkit.plugin.java.JavaPlugin
import org.koin.core.module.dsl.factoryOf
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.bind
import org.koin.dsl.module

val runtimeModule =
    module {
        single { ConnectionMiddlewareChain() }
        single { ChatDecoratorChain() }
        single { ServerListingDecoratorChain() }
        single { TabPlaceholders(listenerRegistry = get()) }
        singleOf(::Permissions)
        singleOf(::TabRenderer)
        singleOf(::PaperFeatureRegistrar)
        singleOf(::PaperIntegrationRegistrar)

        factory {
            PlayerStateListener(
                session = get(),
                time = get(),
                eventBroadcaster = get(),
                reauthorizer = get(),
                errorTracker = get(),
                lateAuthorizationActions = { getAll<LateAuthorizationAction>() },
            )
        }
        factory {
            ConnectionRepository(
                httpService = get<PCBHttp>().connection,
            )
        }

        factory {
            SyncPlayer(
                session = get(),
                time = get(),
                connectionRepository = get(),
                server = get(),
                eventBroadcaster = get(),
                refreshActions = { getAll<PlayerDataRefreshAction>() },
            )
        }
        singleOf(::StoreAutosave) bind BackgroundService::class
        singleOf(::ConnectionLifecycleService) bind ShutdownAction::class
        factoryOf(::CoroutineExceptionListener)
        factory {
            AuthorizeConnectionListener(
                middlewareChain = get(),
                connectionRepository = get(),
                eventBroadcaster = get(),
                errorTracker = get(),
                preAuthorizationChecks = getAll<ConnectionPreAuthorizationCheck>(),
            )
        }
        factory {
            ConnectionAuthorizer(
                connectionRepository = get(),
                middlewareChain = get(),
                preAuthorizationChecks = getAll<ConnectionPreAuthorizationCheck>(),
            )
        }
        single {
            ConnectionReauthorizer(
                session = get(),
                authorizer = get(),
                eventBroadcaster = get(),
                errorTracker = get(),
                minecraftDispatcher = { get<JavaPlugin>().minecraftDispatcher },
            )
        }
        single {
            SessionHandover(
                session = get(),
                server = get(),
                reauthorizer = get(),
                connectionRepository = get(),
                eventBroadcaster = get(),
                time = get(),
                errorTracker = get(),
                minecraftDispatcher = { get<JavaPlugin>().minecraftDispatcher },
                resumeActions = { getAll<OnlinePlayerResumeAction>() },
                missedJoinActions = { getAll<MissedJoinAction>() },
                launch = { work -> get<JavaPlugin>().launch { work() } },
            )
        }
        factoryOf(::EndConnectionListener)
        factoryOf(::StartConnectionListener)
        single {
            OnlinePlayersReporter(
                server = get(),
                connectionRepository = get(),
                timer = get(),
                minecraftDispatcher = { get<JavaPlugin>().minecraftDispatcher },
            )
        } bind BackgroundService::class
        single {
            ServerEventPoller(
                httpService = get<PCBHttp>().serverEvents,
                handlers = { getAll<ServerEventHandler>() },
                errorTracker = get(),
                minecraftDispatcher = { get<JavaPlugin>().minecraftDispatcher },
            )
        } bind BackgroundService::class
        single {
            PlayerPingUpdater(
                server = get(),
                tabRenderer = get(),
                timer = get(),
                minecraftDispatcher = { get<JavaPlugin>().minecraftDispatcher },
            )
        } bind BackgroundService::class
        factory {
            AsyncChatListener(
                decorators = get(),
                forwarders = getAll<ChatForwarder>(),
            )
        }
        factoryOf(::ServerListPingListener)
        factoryOf(::TabListeners)
        factoryOf(::TabResumeAction) bind OnlinePlayerResumeAction::class
        factoryOf(::MaxPlayerCountPlaceholder)
        factoryOf(::OnlinePlayerCountPlaceholder)
        single { DisplayNameRenderer(tabRenderer = get(), stylers = { getAll<PlayerNameStyler>() }) }
        factory { PlayerNamePlaceholder(stylers = { getAll<PlayerNameStyler>() }) }
        factoryOf(::PlayerPingPlaceholder)
        factoryOf(::PlayerWorldPlaceholder)

        paperFeature("runtime") {
            listeners(
                get<AsyncChatListener>(),
                get<AuthorizeConnectionListener>(),
                get<CoroutineExceptionListener>(),
                get<EndConnectionListener>(),
                get<PlayerStateListener>(),
                get<ServerListPingListener>(),
                get<StartConnectionListener>(),
                get<TabListeners>(),
            )
            tabSectionPlaceholder(get<OnlinePlayerCountPlaceholder>(), priority = 100)
            tabSectionPlaceholder(get<MaxPlayerCountPlaceholder>(), priority = 200)
            tabSectionPlaceholder(get<PlayerWorldPlaceholder>(), priority = 300)
            tabPlayerPlaceholder(get<PlayerNamePlaceholder>(), priority = 100)
            tabPlayerPlaceholder(get<PlayerPingPlaceholder>(), priority = 300)
        }
    }
