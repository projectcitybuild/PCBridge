package com.projectcitybuild.pcbridge.features.cosmetics.catalogue

import com.google.gson.JsonParser

internal fun cosmeticDefinition(
    id: String,
    settings: String,
    schemaVersion: Int = 1,
) = CosmeticDefinition(
    id = id,
    name = id,
    schemaVersion = schemaVersion,
    settings = JsonParser.parseString(settings).asJsonObject,
)
