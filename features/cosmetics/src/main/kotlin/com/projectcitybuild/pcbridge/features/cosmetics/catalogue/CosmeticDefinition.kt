package com.projectcitybuild.pcbridge.features.cosmetics.catalogue

import com.google.gson.JsonObject

/**
 * A cosmetic as PCB defines it. The server also saves it in a file.
 *
 * @param id The slot and the key in the slot, for example `trail.flame`.
 * @param schemaVersion The version of the format of [settings].
 */
data class CosmeticDefinition(
    val id: String,
    val name: String,
    val schemaVersion: Int,
    val settings: JsonObject,
)
