package com.projectcitybuild.pcbridge.features.watchdog.domain.rules

import com.projectcitybuild.pcbridge.features.watchdog.domain.data.InventoryRuleFinding
import com.projectcitybuild.pcbridge.features.watchdog.domain.data.ItemIntegrityData

fun interface InventoryIntegrityRule {
    fun inspect(item: ItemIntegrityData): List<InventoryRuleFinding>
}
