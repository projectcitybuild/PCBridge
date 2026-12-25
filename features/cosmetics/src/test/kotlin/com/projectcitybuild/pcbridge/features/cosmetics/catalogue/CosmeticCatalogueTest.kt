package com.projectcitybuild.pcbridge.features.cosmetics.catalogue

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.reflect.TypeToken
import com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.domain.AuraStyle
import com.projectcitybuild.pcbridge.features.cosmetics.effects.particles.domain.ParticleSlots
import com.projectcitybuild.pcbridge.features.cosmetics.effects.pets.domain.PetSlots
import com.projectcitybuild.pcbridge.features.cosmetics.effects.text.domain.TextSlots
import com.projectcitybuild.pcbridge.features.cosmetics.effects.wearables.domain.WearableSlots
import kotlinx.coroutines.test.runTest
import org.bukkit.Material
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test

class CosmeticCatalogueTest {
    private val catalogue = CosmeticCatalogue(
        slots = TextSlots.all + ParticleSlots.all + WearableSlots.all + PetSlots.all,
        // The real function needs a server
        isItem = { it != Material.FIRE && it != Material.AIR },
    )

    private suspend fun shownOf(vararg definitions: CosmeticDefinition): List<String> {
        catalogue.update(definitions.toList())
        return catalogue.current.all.map { it.id }
    }

    private class Imported(
        val id: String,
        val name: String,
        val settings: JsonObject,
    )

    /**
     * The file is a copy of `database/migrations/data/cosmetics.json` in pcb-web.
     */
    @Test
    fun `shows each cosmetic that PCB started with`() = runTest {
        val json = checkNotNull(javaClass.getResource("/cosmetics.json")).readText()
        val imported = Gson().fromJson(json, object : TypeToken<List<Imported>>() {})

        val shown = shownOf(*imported.map { CosmeticDefinition(it.id, it.name, 1, it.settings) }.toTypedArray())

        assertEquals(132, shown.size)
        assertEquals(imported.map { it.id }, shown)
    }

    @Test
    fun `ignores only the definitions that this version cannot show`() = runTest {
        val particle = { type: String, count: String -> """{"particle": {"type": "$type", "count": $count, "spread": 0, "speed": 0}}""" }

        val shown = shownOf(
            cosmeticDefinition("pet.cat", """{"mob": "cat"}"""),
            cosmeticDefinition("pet.dragon", """{"mob": "ender_dragon"}"""),
            cosmeticDefinition("pet.future", """{"mob": "cat"}""", schemaVersion = 2),
            cosmeticDefinition("pet.Not a key", """{"mob": "cat"}"""),
            cosmeticDefinition("cape.red", """{"color": "#FF0000"}"""),
            cosmeticDefinition("hat.fire", """{"item": "fire"}"""),
            cosmeticDefinition("hat.air", """{"item": "air"}"""),
            cosmeticDefinition("hat.object", """{"item": {}}"""),
            cosmeticDefinition("hat.empty", "{}"),
            cosmeticDefinition("trail.most", particle("cloud", "8")),
            cosmeticDefinition("trail.too_many", particle("cloud", "9")),
            cosmeticDefinition("trail.fraction", particle("cloud", "1.5")),
            cosmeticDefinition("trail.needs_block", particle("block", "1")),
            cosmeticDefinition("chat_icon.code", """{"icon": "§kA", "colors": ["#FFFFFF"]}"""),
            cosmeticDefinition("name_color.none", """{"colors": []}"""),
        )

        assertEquals(listOf("pet.cat", "trail.most"), shown)
    }

    // The client selects the color of a note from its speed. Without speed, all notes are green.
    @Test
    fun `an aura uses the speed of its particle`() = runTest {
        shownOf(
            cosmeticDefinition("aura.colors", """{"particle": {"type": "note", "speed": 1}, "shape": "orbit"}"""),
            cosmeticDefinition("aura.green", """{"particle": {"type": "note"}, "shape": "orbit"}"""),
        )

        val speeds = catalogue.current.all.associate { it.id to (it.style as AuraStyle).particle.speed }

        assertEquals(mapOf("aura.colors" to 1.0, "aura.green" to 0.0), speeds)
    }

    // The effects compare the styles by identity. If not, all pets would appear again after each update.
    @Test
    fun `an update replaces only the cosmetics that changed`() = runTest {
        val cat = cosmeticDefinition("pet.cat", """{"mob": "cat"}""")
        val hat = cosmeticDefinition("hat.cake", """{"item": "cake"}""")
        shownOf(cat, hat)
        val before = catalogue.current

        shownOf(cat.copy(), hat.copy(name = "Birthday cake"))

        assertSame(before.find("pet.cat"), catalogue.find("pet.cat"))
        assertNotSame(before.find("hat.cake"), catalogue.find("hat.cake"))
        assertEquals("Birthday cake", catalogue.find("hat.cake")?.displayName)
    }
}
