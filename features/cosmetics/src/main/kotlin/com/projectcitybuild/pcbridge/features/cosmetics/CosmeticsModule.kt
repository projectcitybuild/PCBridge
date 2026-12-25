package com.projectcitybuild.pcbridge.features.cosmetics

import com.github.shynixn.mccoroutine.bukkit.launch
import com.github.shynixn.mccoroutine.bukkit.minecraftDispatcher
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.reflect.TypeToken
import com.projectcitybuild.pcbridge.core.filestorage.JsonFileStorage
import com.projectcitybuild.pcbridge.core.outbox.contracts.OutboxEventHandler
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.PCBHttp
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftCosmeticData
import com.projectcitybuild.pcbridge.features.cosmetics.catalogue.CosmeticCatalogue
import com.projectcitybuild.pcbridge.features.cosmetics.catalogue.CosmeticCatalogueLoader
import com.projectcitybuild.pcbridge.features.cosmetics.catalogue.CosmeticDefinition
import com.projectcitybuild.pcbridge.features.cosmetics.catalogue.hooks.events.CosmeticsChangedHandler
import com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.domain.ParticleEmitter
import com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.domain.ParticleSlots
import com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.hooks.ArrowTrails
import com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.hooks.MovementParticles
import com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.hooks.TeleportEffects
import com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.hooks.listeners.ArrowLaunchListener
import com.projectcitybuild.pcbridge.features.cosmetics.effects.pets.domain.PetSlots
import com.projectcitybuild.pcbridge.features.cosmetics.effects.pets.hooks.PetFollower
import com.projectcitybuild.pcbridge.features.cosmetics.effects.pets.hooks.listeners.PetInteractListener
import com.projectcitybuild.pcbridge.features.cosmetics.effects.text.domain.TextSlots
import com.projectcitybuild.pcbridge.features.cosmetics.effects.text.hooks.CosmeticChatIconStyler
import com.projectcitybuild.pcbridge.features.cosmetics.effects.text.hooks.CosmeticNameStyler
import com.projectcitybuild.pcbridge.features.cosmetics.effects.text.hooks.NameStyleUpdater
import com.projectcitybuild.pcbridge.features.cosmetics.effects.text.hooks.listeners.StyledConnectionMessageListener
import com.projectcitybuild.pcbridge.features.cosmetics.effects.wearables.domain.WearableSlots
import com.projectcitybuild.pcbridge.features.cosmetics.effects.wearables.hooks.HatDisplay
import com.projectcitybuild.pcbridge.features.cosmetics.entities.CosmeticEntities
import com.projectcitybuild.pcbridge.features.cosmetics.loadout.LoadoutRecorder
import com.projectcitybuild.pcbridge.features.cosmetics.loadout.Loadouts
import com.projectcitybuild.pcbridge.features.cosmetics.loadout.domain.services.LoadoutOutbox
import com.projectcitybuild.pcbridge.features.cosmetics.loadout.domain.services.LoadoutOutboxHandler
import com.projectcitybuild.pcbridge.features.cosmetics.loadout.hooks.commands.LoadoutCommand
import com.projectcitybuild.pcbridge.features.cosmetics.loadout.hooks.dialogs.LoadoutDialog
import com.projectcitybuild.pcbridge.features.cosmetics.loadout.hooks.listeners.CosmeticEntityListener
import com.projectcitybuild.pcbridge.features.cosmetics.loadout.hooks.listeners.LoadoutDialogListener
import com.projectcitybuild.pcbridge.features.cosmetics.loadout.hooks.listeners.LoadoutLeaveListener
import com.projectcitybuild.pcbridge.features.cosmetics.moments.domain.FireworkShow
import com.projectcitybuild.pcbridge.features.cosmetics.moments.domain.Moment
import com.projectcitybuild.pcbridge.features.cosmetics.moments.domain.MomentDirector
import com.projectcitybuild.pcbridge.features.cosmetics.moments.domain.Party
import com.projectcitybuild.pcbridge.features.cosmetics.moments.hooks.commands.MomentCommand
import com.projectcitybuild.pcbridge.features.cosmetics.moments.hooks.commands.MomentStartCommand
import com.projectcitybuild.pcbridge.features.cosmetics.moments.hooks.commands.MomentStopCommand
import com.projectcitybuild.pcbridge.features.cosmetics.photomode.domain.PhotoPoses
import com.projectcitybuild.pcbridge.features.cosmetics.photomode.hooks.commands.PhotoCommand
import com.projectcitybuild.pcbridge.features.cosmetics.photomode.hooks.commands.PhotoEndCommand
import com.projectcitybuild.pcbridge.features.cosmetics.photomode.hooks.commands.PhotoLookCommand
import com.projectcitybuild.pcbridge.features.cosmetics.photomode.hooks.commands.PhotoPoseCommand
import com.projectcitybuild.pcbridge.features.cosmetics.settings.CosmeticSettings
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticTickHandler
import com.projectcitybuild.pcbridge.features.cosmetics.ticking.CosmeticTicker
import com.projectcitybuild.pcbridge.features.cosmetics.visibility.CosmeticAudience
import com.projectcitybuild.pcbridge.platform.paper.teleportation.TeleportObserver
import com.projectcitybuild.pcbridge.runtime.chat.ChatIconStyler
import com.projectcitybuild.pcbridge.runtime.features.paperFeature
import com.projectcitybuild.pcbridge.runtime.lifecycle.BackgroundService
import com.projectcitybuild.pcbridge.runtime.playername.PlayerNameStyler
import com.projectcitybuild.pcbridge.runtime.serverevents.ServerEventHandler
import org.bukkit.plugin.java.JavaPlugin
import org.koin.core.module.Module
import org.koin.core.module.dsl.factoryOf
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.bind
import org.koin.dsl.module

/**
 * Items that players buy in PCB to change how they look, and photo mode and
 * moments, which use the same systems.
 *
 * Players need permissions for the commands. See "Cosmetics" in the README.
 */
val cosmeticsModule =
    module {
        paperFeature("cosmetics") {
            commands(
                get<LoadoutCommand>(),
                get<PhotoCommand>(),
                get<MomentCommand>(),
            )
            listeners(
                get<ArrowLaunchListener>(),
                get<CosmeticEntityListener>(),
                get<LoadoutDialogListener>(),
                get<LoadoutLeaveListener>(),
                get<PetInteractListener>(),
                get<StyledConnectionMessageListener>(),
            )
        }

        catalogue()
        loadout()
        effectSystems()
        textEffects()
        particleEffects()
        wearables()
        pets()
        photoMode()
        moments()
    }

private fun Module.catalogue() {
    // The order of the menu
    single { CosmeticCatalogue(slots = TextSlots.all + ParticleSlots.all + WearableSlots.all + PetSlots.all) }
    single {
        val http = get<PCBHttp>()
        CosmeticCatalogueLoader(
            catalogue = get(),
            fetch = { http.cosmetics.all().map { it.toDefinition() } },
            file = get<JavaPlugin>().dataFolder.resolve("cache/cosmetics.json"),
            fileStorage = JsonFileStorage(typeToken = object : TypeToken<List<CosmeticDefinition>>() {}),
            timer = get(),
        )
    } bind BackgroundService::class
    factoryOf(::CosmeticsChangedHandler) bind ServerEventHandler::class
}

private fun MinecraftCosmeticData.toDefinition() = CosmeticDefinition(
    id = id,
    name = name,
    schemaVersion = schemaVersion,
    // The slot refuses empty settings, thus this does not affect other cosmetics
    settings = Gson().toJsonTree(settings) as? JsonObject ?: JsonObject(),
)

private fun Module.loadout() {
    single<LoadoutRecorder> { LoadoutOutbox(outbox = get()) }
    single { Loadouts(catalogue = get(), session = get(), recorder = get()) }
    single {
        val http = get<PCBHttp>()
        LoadoutOutboxHandler(
            send = { playerUUID, cosmeticIds, changedAt -> http.loadouts.save(playerUUID, cosmeticIds, changedAt) },
            // `Loadouts` needs the outbox, and the outbox needs this handler
            onRecorded = { playerUUID, changedAt -> get<Loadouts>().onRecorded(playerUUID, changedAt) },
        )
    } bind OutboxEventHandler::class
    factoryOf(::LoadoutDialog)
    factory { LoadoutCommand(plugin = get<JavaPlugin>(), dialog = get()) }
    factoryOf(::LoadoutDialogListener)
    factoryOf(::LoadoutLeaveListener)
}

private fun Module.effectSystems() {
    singleOf(::CosmeticSettings)
    singleOf(::CosmeticAudience)
    single {
        CosmeticEntities(
            server = get(),
            plugin = get<JavaPlugin>(),
            minecraftDispatcher = { get<JavaPlugin>().minecraftDispatcher },
        )
    } bind BackgroundService::class
    single {
        CosmeticTicker(
            server = get(),
            audience = get(),
            plugin = get<JavaPlugin>(),
            errorTracker = get(),
            minecraftDispatcher = { get<JavaPlugin>().minecraftDispatcher },
            handlers = { getAll<CosmeticTickHandler>() },
        )
    } bind BackgroundService::class
    factoryOf(::CosmeticEntityListener)
}

private fun Module.textEffects() {
    singleOf(::CosmeticChatIconStyler) bind ChatIconStyler::class
    singleOf(::CosmeticNameStyler) bind PlayerNameStyler::class
    single {
        NameStyleUpdater(
            loadouts = get(),
            session = get(),
            renderer = get(),
            launch = { work -> get<JavaPlugin>().launch { work() } },
        )
    } bind CosmeticTickHandler::class
    factoryOf(::StyledConnectionMessageListener)
}

private fun Module.particleEffects() {
    single { MovementParticles(loadouts = get(), emitter = ParticleEmitter()) } bind CosmeticTickHandler::class
    single { ArrowTrails(loadouts = get(), audience = get()) } bind CosmeticTickHandler::class
    factoryOf(::ArrowLaunchListener)
    single { TeleportEffects(loadouts = get(), audience = get()) } bind TeleportObserver::class
}

private fun Module.wearables() {
    single { HatDisplay(loadouts = get()) } bind CosmeticTickHandler::class
}

private fun Module.pets() {
    single { PetFollower(loadouts = get(), audience = get(), entities = get()) } bind CosmeticTickHandler::class
    factoryOf(::PetInteractListener)
}

private fun Module.photoMode() {
    single { PhotoPoses(entities = get(), audience = get()) } bind CosmeticTickHandler::class
    factory {
        val plugin = get<JavaPlugin>()
        PhotoCommand(
            poseCommand = PhotoPoseCommand(plugin, photoPoses = get()),
            lookCommand = PhotoLookCommand(plugin, photoPoses = get()),
            endCommand = PhotoEndCommand(plugin, photoPoses = get()),
        )
    }
}

/**
 * Staff start the moments, because PCB cannot sell an item that a player uses one
 * time. When it can, call [MomentDirector.start] with the name of the buyer.
 */
private fun Module.moments() {
    single {
        MomentDirector(
            server = get(),
            settings = get(),
            shows = mapOf(
                Moment.FIREWORKS to FireworkShow(entities = get()),
                Moment.PARTY to Party(),
            ),
        )
    } bind CosmeticTickHandler::class
    factory {
        val plugin = get<JavaPlugin>()
        MomentCommand(
            startCommand = MomentStartCommand(plugin, server = get(), director = get()),
            stopCommand = MomentStopCommand(plugin, director = get()),
        )
    }
}
