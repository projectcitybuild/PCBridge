package com.projectcitybuild.pcbridge.features.cosmetics.effects.wearables.domain

import com.projectcitybuild.pcbridge.features.cosmetics.catalogue.CosmeticSlot
import org.bukkit.Material

class HatStyle(
    val item: Material,
)

object WearableSlots {
    val HAT = CosmeticSlot("hat", "Hat") { HatStyle(it.item("item")) }

    val all = listOf(HAT)
}
