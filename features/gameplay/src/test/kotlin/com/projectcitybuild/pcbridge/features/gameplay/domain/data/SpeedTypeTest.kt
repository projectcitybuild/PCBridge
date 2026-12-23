package com.projectcitybuild.pcbridge.features.gameplay.domain.data

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SpeedTypeTest {
    @Test
    fun `converts the scale to Bukkit speeds`() {
        assertEquals(0f, SpeedType.FLY.toBukkit(0.0))
        assertEquals(0.05f, SpeedType.FLY.toBukkit(0.5))
        assertEquals(0.1f, SpeedType.FLY.toBukkit(1.0))
        assertEquals(0.2f, SpeedType.WALK.toBukkit(1.0))
        assertEquals(0.6f, SpeedType.WALK.toBukkit(5.5), 0.0001f)
        assertEquals(1f, SpeedType.WALK.toBukkit(10.0))
    }

    @Test
    fun `limits a saved speed that is outside the scale`() {
        assertEquals(1f, SpeedType.FLY.toBukkit(10.5))
        assertEquals(0f, SpeedType.WALK.toBukkit(-1.0))
    }
}
