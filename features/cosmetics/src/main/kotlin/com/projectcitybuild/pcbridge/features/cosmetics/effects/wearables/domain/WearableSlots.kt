package com.projectcitybuild.pcbridge.features.cosmetics.effects.wearables.domain

import com.projectcitybuild.pcbridge.features.cosmetics.catalogue.CosmeticSlot
import org.bukkit.Material

class HatStyle(
    val item: Material,
)

/**
 * @param scale The size of the item. 1 is the size of a block.
 * @param tilt The angle of the item on the back, in degrees.
 */
class BackItemStyle(
    val item: Material,
    val scale: Float,
    val tilt: Float,
)

object WearableSlots {
    val HAT = CosmeticSlot("hat", "Hat") { HatStyle(it.item("item")) }
    val BACK = CosmeticSlot("back", "Back item") {
        BackItemStyle(
            item = it.item("item"),
            scale = it.number("scale", 0.1..1.5).toFloat(),
            tilt = it.number("tilt", -180.0..180.0).toFloat(),
        )
    }

    val all = listOf(HAT, BACK)
}
