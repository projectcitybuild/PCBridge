package com.projectcitybuild.pcbridge.core.l10n

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder

class GameplayStrings internal constructor() {
    val burnCommandDescription = "Sets a player's fire duration"
    val extinguishCommandDescription = "Extinguishes a player"
    val feedCommandDescription = "Restores a player's hunger"
    val gameModeCommandDescription = "Changes a player's game mode"
    val godCommandDescription = "Toggles whether a player can take damage"
    val healCommandDescription = "Restores a player's health"
    val iceCommandDescription = "Freezes a player for a duration"
    val killCommandDescription = "Kills a player"
    val purgeCommandDescription = "Removes a player's active potion effects"
    val dieCommandDescription = "Kills a player"
    val flySpeedCommandDescription = "Changes a player's flying speed"
    val walkSpeedCommandDescription = "Changes a player's walking speed"
    val xpCommandDescription = "Changes a player's experience points"
    val timeCommandDescription = "Views or changes world time"
    val playerTimeCommandDescription = "Views or changes a player's personal time"
    val weatherCommandDescription = "Changes the weather in a world"
    val playerWeatherCommandDescription = "Views or changes a player's personal weather"

    fun playerFlySpeedSet(
        name: String,
        speed: Double,
    ) = mm(
        "<${Hex.SUCCESS}>Set the flying speed of <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> " +
            "to <${Hex.DYNAMIC}><speed></${Hex.DYNAMIC}></${Hex.SUCCESS}>",
        Placeholder.unparsed("name", name),
        Placeholder.unparsed("speed", speed.toString().removeSuffix(".0")),
    )

    fun playerWalkSpeedSet(
        name: String,
        speed: Double,
    ) = mm(
        "<${Hex.SUCCESS}>Set the walking speed of <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> " +
            "to <${Hex.DYNAMIC}><speed></${Hex.DYNAMIC}></${Hex.SUCCESS}>",
        Placeholder.unparsed("name", name),
        Placeholder.unparsed("speed", speed.toString().removeSuffix(".0")),
    )

    fun playerSetOnFire(name: String) = mm(
        "<${Hex.SUCCESS}>Set <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> on fire</${Hex.SUCCESS}>",
        Placeholder.unparsed("name", name),
    )

    fun playerExtinguished(name: String) = mm(
        "<${Hex.SUCCESS}>Extinguished <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}></${Hex.SUCCESS}>",
        Placeholder.unparsed("name", name),
    )

    fun playerNotOnFire(name: String) = mm(
        "<${Hex.SECONDARY}><${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> is not on fire</${Hex.SECONDARY}>",
        Placeholder.unparsed("name", name),
    )

    fun playerFed(name: String) = mm(
        "<${Hex.SUCCESS}>Fed <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}></${Hex.SUCCESS}>",
        Placeholder.unparsed("name", name),
    )

    fun playerGameModeChanged(
        name: String,
        gameMode: String,
    ) = mm(
        "<${Hex.SUCCESS}>Changed <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}>'s game mode to " +
            "<${Hex.DYNAMIC}><game-mode></${Hex.DYNAMIC}></${Hex.SUCCESS}>",
        Placeholder.unparsed("name", name),
        Placeholder.unparsed("game-mode", gameMode),
    )

    fun playerGodModeEnabled(name: String) = mm(
        "<${Hex.SUCCESS}>God mode is on for <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}></${Hex.SUCCESS}>",
        Placeholder.unparsed("name", name),
    )

    fun playerGodModeDisabled(name: String) = mm(
        "<${Hex.SUCCESS}>God mode is off for <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}></${Hex.SUCCESS}>",
        Placeholder.unparsed("name", name),
    )

    fun playerHealed(name: String) = mm(
        "<${Hex.SUCCESS}>Healed <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}></${Hex.SUCCESS}>",
        Placeholder.unparsed("name", name),
    )

    fun playerIced(
        name: String,
        seconds: Int,
    ) = mm(
        "<${Hex.SUCCESS}>Iced <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> for " +
            "<${Hex.DYNAMIC}><seconds></${Hex.DYNAMIC}> seconds</${Hex.SUCCESS}>",
        Placeholder.unparsed("name", name),
        Placeholder.unparsed("seconds", seconds.toString()),
    )

    fun playerKilled(name: String) = mm(
        "<${Hex.SUCCESS}>Killed <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}></${Hex.SUCCESS}>",
        Placeholder.unparsed("name", name),
    )

    fun killedBy(name: String) = mm(
        "<${Hex.SECONDARY}>You were killed by <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}></${Hex.SECONDARY}>",
        Placeholder.unparsed("name", name),
    )

    val noActivePotionEffects = mm("<${Hex.SECONDARY}>No active potion effects to purge</${Hex.SECONDARY}>")

    fun playerEffectsPurged(
        num: Int,
        name: String,
    ) = mm(
        "<${Hex.SUCCESS}>Removed <${Hex.DYNAMIC}><num></${Hex.DYNAMIC}> active potion effects " +
            "from <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}></${Hex.SUCCESS}>",
        Placeholder.unparsed("num", num.toString()),
        Placeholder.unparsed("name", name),
    )

    val playerDied = mm("<${Hex.ERROR}>You died.</${Hex.ERROR}>")

    fun playerExperienceSet(
        name: String,
        experience: Int,
    ) = mm(
        "<${Hex.SUCCESS}>Set <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}>'s experience points to " +
            "<${Hex.DYNAMIC}><experience></${Hex.DYNAMIC}>.</${Hex.SUCCESS}>",
        Placeholder.unparsed("name", name),
        Placeholder.unparsed("experience", experience.toString()),
    )

    fun playerExperienceAdded(
        name: String,
        amount: Long,
        currentExperience: Int,
    ) = mm(
        "<${Hex.SUCCESS}>Added <${Hex.DYNAMIC}><amount></${Hex.DYNAMIC}> experience points to " +
            "<${Hex.DYNAMIC}><name></${Hex.DYNAMIC}>. " +
            "They now have <${Hex.DYNAMIC}><current-experience></${Hex.DYNAMIC}> experience points.</${Hex.SUCCESS}>",
        Placeholder.unparsed("name", name),
        Placeholder.unparsed("amount", amount.toString()),
        Placeholder.unparsed("current-experience", currentExperience.toString()),
    )

    fun playerExperienceSubtracted(
        name: String,
        amount: Long,
        currentExperience: Int,
    ) = mm(
        "<${Hex.SUCCESS}>Subtracted <${Hex.DYNAMIC}><amount></${Hex.DYNAMIC}> experience points " +
            "from <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}>. " +
            "They now have <${Hex.DYNAMIC}><current-experience></${Hex.DYNAMIC}> experience points.</${Hex.SUCCESS}>",
        Placeholder.unparsed("name", name),
        Placeholder.unparsed("amount", amount.toString()),
        Placeholder.unparsed("current-experience", currentExperience.toString()),
    )

    fun playerExperienceReset(name: String) = mm(
        "<${Hex.SUCCESS}>Reset <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}>'s experience points to 0.</${Hex.SUCCESS}>",
        Placeholder.unparsed("name", name),
    )

    fun worldTimeCurrent(
        world: String,
        time: String,
    ) = mm(
        "<${Hex.SECONDARY}>The time in <${Hex.DYNAMIC}><world></${Hex.DYNAMIC}> is " +
            "<${Hex.DYNAMIC}><time></${Hex.DYNAMIC}></${Hex.SECONDARY}>",
        Placeholder.unparsed("world", world),
        Placeholder.unparsed("time", time),
    )

    fun worldTimeSet(
        world: String,
        time: String,
    ) = mm(
        "<${Hex.SUCCESS}>Set the time in <${Hex.DYNAMIC}><world></${Hex.DYNAMIC}> to " +
            "<${Hex.DYNAMIC}><time></${Hex.DYNAMIC}></${Hex.SUCCESS}>",
        Placeholder.unparsed("world", world),
        Placeholder.unparsed("time", time),
    )

    val errorTimeWorldRequired = mm("<${Hex.ERROR}>Specify a world when using this command from the console</${Hex.ERROR}>")

    fun worldTimeAdded(
        world: String,
        time: String,
    ) = mm(
        "<${Hex.SUCCESS}>Added <${Hex.DYNAMIC}><time></${Hex.DYNAMIC}> to the time in " +
            "<${Hex.DYNAMIC}><world></${Hex.DYNAMIC}></${Hex.SUCCESS}>",
        Placeholder.unparsed("time", time),
        Placeholder.unparsed("world", world),
    )

    fun playerTimeNormal(name: String) = mm(
        "<${Hex.SECONDARY}><${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> uses the world's time</${Hex.SECONDARY}>",
        Placeholder.unparsed("name", name),
    )

    fun playerTimeCurrent(
        name: String,
        time: String,
        relative: Boolean,
    ) = mm(
        "<${Hex.SECONDARY}><${Hex.DYNAMIC}><name></${Hex.DYNAMIC}>'s personal time is " +
            "<${Hex.DYNAMIC}><time></${Hex.DYNAMIC}> " +
            "(<${Hex.DYNAMIC}><mode></${Hex.DYNAMIC}>)</${Hex.SECONDARY}>",
        Placeholder.unparsed("name", name),
        Placeholder.unparsed("time", time),
        Placeholder.unparsed("mode", if (relative) "relative" else "fixed"),
    )

    fun playerTimeSet(
        name: String,
        time: String,
        relative: Boolean,
    ) = mm(
        "<${Hex.SUCCESS}>Set <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}>'s personal time to " +
            "<${Hex.DYNAMIC}><time></${Hex.DYNAMIC}> " +
            "(<${Hex.DYNAMIC}><mode></${Hex.DYNAMIC}>)</${Hex.SUCCESS}>",
        Placeholder.unparsed("name", name),
        Placeholder.unparsed("time", time),
        Placeholder.unparsed("mode", if (relative) "relative" else "fixed"),
    )

    fun playerTimeReset(name: String) = mm(
        "<${Hex.SUCCESS}>Reset <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}>'s personal time to the world's time</${Hex.SUCCESS}>",
        Placeholder.unparsed("name", name),
    )

    fun weatherSet(
        world: String,
        weather: String,
        durationSeconds: Int?,
    ) = if (durationSeconds == null) {
        mm(
            "<${Hex.SUCCESS}>Set the weather in <${Hex.DYNAMIC}><world></${Hex.DYNAMIC}> to " +
                "<${Hex.DYNAMIC}><weather></${Hex.DYNAMIC}></${Hex.SUCCESS}>",
            Placeholder.unparsed("world", world),
            Placeholder.unparsed("weather", weather),
        )
    } else {
        mm(
            "<${Hex.SUCCESS}>Set the weather in <${Hex.DYNAMIC}><world></${Hex.DYNAMIC}> to " +
                "<${Hex.DYNAMIC}><weather></${Hex.DYNAMIC}> " +
                "for <${Hex.DYNAMIC}><duration></${Hex.DYNAMIC}> seconds</${Hex.SUCCESS}>",
            Placeholder.unparsed("world", world),
            Placeholder.unparsed("weather", weather),
            Placeholder.unparsed("duration", durationSeconds.toString()),
        )
    }

    fun playerWeatherNormal(name: String) = mm(
        "<${Hex.SECONDARY}><${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> uses the world's weather</${Hex.SECONDARY}>",
        Placeholder.unparsed("name", name),
    )

    fun playerWeatherCurrent(
        name: String,
        weather: String,
    ) = mm(
        "<${Hex.SECONDARY}><${Hex.DYNAMIC}><name></${Hex.DYNAMIC}>'s personal weather is " +
            "<${Hex.DYNAMIC}><weather></${Hex.DYNAMIC}></${Hex.SECONDARY}>",
        Placeholder.unparsed("name", name),
        Placeholder.unparsed("weather", weather),
    )

    fun playerWeatherSet(
        name: String,
        weather: String,
    ) = mm(
        "<${Hex.SUCCESS}>Set <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}>'s personal weather to " +
            "<${Hex.DYNAMIC}><weather></${Hex.DYNAMIC}></${Hex.SUCCESS}>",
        Placeholder.unparsed("name", name),
        Placeholder.unparsed("weather", weather),
    )

    fun playerWeatherReset(name: String) = mm(
        "<${Hex.SUCCESS}>Reset <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}>'s personal weather to the world's weather</${Hex.SUCCESS}>",
        Placeholder.unparsed("name", name),
    )

    fun errorInvalidTime(time: String) = mm(
        "<${Hex.ERROR}>Invalid time: <${Hex.DYNAMIC}><time></${Hex.DYNAMIC}></${Hex.ERROR}>",
        Placeholder.unparsed("time", time),
    )

    fun errorWorldNotFound(world: String) = mm(
        "<${Hex.ERROR}>World <${Hex.DYNAMIC}><world></${Hex.DYNAMIC}> was not found</${Hex.ERROR}>",
        Placeholder.unparsed("world", world),
    )

    val errorWeatherWorldRequired = mm("<${Hex.ERROR}>Specify a world when using this command from the console</${Hex.ERROR}>")

    fun errorPlayerMaxHealthUnavailable(name: String) = mm(
        "<${Hex.ERROR}>Player <${Hex.DYNAMIC}><name></${Hex.DYNAMIC}> has no maximum-health attribute</${Hex.ERROR}>",
        Placeholder.unparsed("name", name),
    )
}
