package com.projectcitybuild.pcbridge.features.gameplay.domain.services

import com.projectcitybuild.pcbridge.features.gameplay.domain.data.WeatherMode
import org.bukkit.Server
import org.bukkit.World

class WorldWeatherService(
    private val server: Server,
) {
    fun resolveWorld(
        selector: String?,
        defaultWorld: World?,
    ): WorldWeatherResolution = when {
        selector != null -> server.getWorld(selector)?.let(WorldWeatherResolution::Found)
            ?: WorldWeatherResolution.Missing(selector)
        defaultWorld != null -> WorldWeatherResolution.Found(defaultWorld)
        else -> WorldWeatherResolution.RequiresWorld
    }

    fun set(
        world: World,
        weather: WeatherMode,
        durationSeconds: Int?,
    ) {
        world.setStorm(weather != WeatherMode.CLEAR)
        world.isThundering = weather == WeatherMode.THUNDER
        if (durationSeconds != null) {
            val ticks = durationSeconds * TICKS_PER_SECOND
            world.weatherDuration = ticks
            if (weather == WeatherMode.THUNDER) world.thunderDuration = ticks
        }
    }

    private companion object {
        const val TICKS_PER_SECOND = 20
    }
}

sealed interface WorldWeatherResolution {
    data class Found(
        val world: World,
    ) : WorldWeatherResolution

    data class Missing(
        val name: String,
    ) : WorldWeatherResolution

    data object RequiresWorld : WorldWeatherResolution
}
