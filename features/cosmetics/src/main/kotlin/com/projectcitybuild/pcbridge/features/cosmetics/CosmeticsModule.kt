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
import com.projectcitybuild.pcbridge.features.cosmetics.catalogue.hooks.listeners.CosmeticsWebhookListener
import com.projectcitybuild.pcbridge.features.cosmetics.catalogue.hooks.webhooks.CosmeticsWebhookRoute
import com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.domain.ParticleEmitter
import com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.domain.ParticleSlots
import com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.hooks.MovementParticles
import com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.hooks.TeleportEffects
import com.projectcitybuild.pcbridge.features.cosmetics.effects.pets.domain.PetSlots
import com.projectcitybuild.pcbridge.features.cosmetics.effects.pets.hooks.PetFollower
import com.projectcitybuild.pcbridge.features.cosmetics.effects.text.domain.TextSlots
import com.projectcitybuild.pcbridge.features.cosmetics.effects.text.hooks.CosmeticNameStyler
import com.projectcitybuild.pcbridge.features.cosmetics.effects.text.hooks.NameStyleUpdater
import com.projectcitybuild.pcbridge.features.cosmetics.effects.text.hooks.decorators.ChatColorDecorator
import com.projectcitybuild.pcbridge.features.cosmetics.effects.text.hooks.decorators.ChatTitleDecorator
import com.projectcitybuild.pcbridge.features.cosmetics.effects.text.hooks.listeners.StyledConnectionMessageListener
import com.projectcitybuild.pcbridge.features.cosmetics.effects.wearables.domain.WearableSlots
import com.projectcitybuild.pcbridge.features.cosmetics.effects.wearables.hooks.BackItemDisplay
import com.projectcitybuild.pcbridge.features.cosmetics.effects.wearables.hooks.HatDisplay
import com.projectcitybuild.pcbridge.features.cosmetics.entities.CosmeticEntities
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
import com.projectcitybuild.pcbridge.features.cosmetics.wardrobe.LoadoutRecorder
import com.projectcitybuild.pcbridge.features.cosmetics.wardrobe.Wardrobe
import com.projectcitybuild.pcbridge.features.cosmetics.wardrobe.domain.services.LoadoutOutbox
import com.projectcitybuild.pcbridge.features.cosmetics.wardrobe.domain.services.LoadoutOutboxHandler
import com.projectcitybuild.pcbridge.features.cosmetics.wardrobe.hooks.commands.WardrobeCommand
import com.projectcitybuild.pcbridge.features.cosmetics.wardrobe.hooks.dialogs.WardrobeDialog
import com.projectcitybuild.pcbridge.features.cosmetics.wardrobe.hooks.listeners.CosmeticEntityListener
import com.projectcitybuild.pcbridge.features.cosmetics.wardrobe.hooks.listeners.WardrobeDialogListener
import com.projectcitybuild.pcbridge.features.cosmetics.wardrobe.hooks.listeners.WardrobeLeaveListener
import com.projectcitybuild.pcbridge.platform.webserver.WebhookRoute
import com.projectcitybuild.pcbridge.runtime.features.paperFeature
import com.projectcitybuild.pcbridge.runtime.lifecycle.BackgroundService
import com.projectcitybuild.pcbridge.runtime.playername.PlayerNameStyler
import com.projectcitybuild.pcbridge.shared.teleportation.TeleportObserver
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
                get<WardrobeCommand>(),
                get<PhotoCommand>(),
                get<MomentCommand>(),
            )
            listeners(
                get<CosmeticsWebhookListener>(),
                get<CosmeticEntityListener>(),
                get<WardrobeDialogListener>(),
                get<WardrobeLeaveListener>(),
                get<StyledConnectionMessageListener>(),
            )
            // Before the role and the badge, thus it is adjacent to the name
            chatSenderDecorator(get<ChatTitleDecorator>(), priority = 50)
            // After the emoji and the links, thus all the text has the color
            chatMessageDecorator(get<ChatColorDecorator>(), priority = 300)
        }

        catalogue()
        wardrobe()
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
    singleOf(::CosmeticsWebhookRoute) bind WebhookRoute::class
    factoryOf(::CosmeticsWebhookListener)
}

private fun MinecraftCosmeticData.toDefinition() = CosmeticDefinition(
    id = id,
    name = name,
    schemaVersion = schemaVersion,
    // The slot refuses empty settings, thus this does not affect other cosmetics
    settings = Gson().toJsonTree(settings) as? JsonObject ?: JsonObject(),
)

private fun Module.wardrobe() {
    single<LoadoutRecorder> { LoadoutOutbox(outbox = get()) }
    single { Wardrobe(catalogue = get(), session = get(), recorder = get()) }
    single {
        val http = get<PCBHttp>()
        LoadoutOutboxHandler(
            send = { playerUUID, cosmeticIds, changedAt -> http.loadouts.save(playerUUID, cosmeticIds, changedAt) },
            // The wardrobe needs the outbox, and the outbox needs this handler
            onRecorded = { playerUUID, changedAt -> get<Wardrobe>().onRecorded(playerUUID, changedAt) },
        )
    } bind OutboxEventHandler::class
    factoryOf(::WardrobeDialog)
    factory { WardrobeCommand(plugin = get<JavaPlugin>(), dialog = get()) }
    factoryOf(::WardrobeDialogListener)
    factoryOf(::WardrobeLeaveListener)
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
    singleOf(::CosmeticNameStyler) bind PlayerNameStyler::class
    single {
        NameStyleUpdater(
            wardrobe = get(),
            session = get(),
            renderer = get(),
            launch = { work -> get<JavaPlugin>().launch { work() } },
        )
    } bind CosmeticTickHandler::class
    factoryOf(::ChatTitleDecorator)
    factoryOf(::ChatColorDecorator)
    factoryOf(::StyledConnectionMessageListener)
}

private fun Module.particleEffects() {
    single { MovementParticles(wardrobe = get(), emitter = ParticleEmitter()) } bind CosmeticTickHandler::class
    single { TeleportEffects(wardrobe = get(), audience = get()) } bind TeleportObserver::class
}

private fun Module.wearables() {
    single { HatDisplay(wardrobe = get()) } bind CosmeticTickHandler::class
    single { BackItemDisplay(wardrobe = get(), entities = get()) } bind CosmeticTickHandler::class
}

private fun Module.pets() {
    single { PetFollower(wardrobe = get(), entities = get()) } bind CosmeticTickHandler::class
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
