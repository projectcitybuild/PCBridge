package com.projectcitybuild.pcbridge.core.l10n

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Location
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertAll
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.lang.reflect.Modifier

/**
 * The first tests call every message in [StringsEn], so that new messages are checked automatically.
 */
class StringsEnTest {
    private val strings = StringsEn()

    @Test
    fun `every message shows its arguments literally and never runs markup from them`() {
        val messages = parameterizedMessages()
        assertTrue(messages.size > 50, "Expected to discover the localized messages but found ${messages.size}")

        assertAll(
            messages.map { message ->
                {
                    val arguments = message.method.parameterTypes.mapIndexed(::sampleArgument)
                    val component = message.render(arguments)
                    val text = component.visibleText()

                    arguments.flatMap(::expectedText).forEach { expected ->
                        assertTrue(text.contains(expected), "$message must show '$expected' but was: $text")
                    }
                    val events = component.descendants().mapNotNull { it.clickEvent()?.textPayload() }
                    assertFalse("/op attacker" in events, "$message must not run a command from its arguments")
                }
            },
        )
    }

    @Test
    fun `no message shows an unresolved placeholder`() {
        val parameterized = parameterizedMessages().associate { message ->
            // Safe arguments, so that each remaining tag comes from the template
            val arguments = message.method.parameterTypes.mapIndexed { index, type ->
                sampleArgument(index, type, text = "text-$index")
            }
            message.toString() to message.render(arguments)
        }
        val fixed = messageGroups().flatMap { group ->
            group.javaClass.methods
                .filter { it.isMessage() && it.parameterCount == 0 }
                .map { "${group.javaClass.simpleName}.${it.name}" to it.invoke(group) as Component }
        }

        assertAll(
            (parameterized.toList() + fixed).map { (name, component) ->
                {
                    val text = component.visibleText()
                    assertFalse(Regex("</?[a-z#][^>]*>").containsMatchIn(text), "$name shows a raw tag: $text")
                }
            },
        )
    }

    @Test
    fun `no message shows null when an optional argument is missing`() {
        val rendered = parameterizedMessages().flatMap { message ->
            val types = message.method.parameterTypes
            types.indices
                .filterNot { types[it].isPrimitive }
                .mapNotNull { missing ->
                    val arguments = types.mapIndexed { index, type ->
                        if (index == missing) null else sampleArgument(index, type)
                    }
                    message.renderOrNullIfRequired(arguments)?.let { "$message argument $missing" to it.visibleText() }
                }
        }
        assertTrue(rendered.isNotEmpty(), "Expected to discover messages with optional arguments")

        assertAll(
            rendered.map { (name, text) ->
                { assertFalse(text.contains("null"), "$name shows null: $text") }
            },
        )
    }

    @Test
    fun `component arguments keep their own formatting`() {
        val name = Component.text("Custom name", NamedTextColor.BLUE).decorate(TextDecoration.BOLD)

        val inserted = strings.building.renamedItem(name).descendants().single { it.plainText() == "Custom name" }

        assertEquals(NamedTextColor.BLUE, inserted.color())
        assertTrue(inserted.hasDecoration(TextDecoration.BOLD))
    }

    @Test
    fun `interactive messages run the advertised command`() {
        assertEquals(listOf("/build Sky Castle"), commands(strings.builds.buildCreatedAnnouncement("Notch", "Sky Castle")))
        assertEquals(listOf("/build Sky Castle"), commands(strings.builds.buildVoteAnnouncement("Notch", "Sky Castle")))
        assertEquals(listOf("/tp accept Notch", "/tp deny Notch"), commands(strings.teleportation.teleportRequestReceived("Notch")))
        assertEquals(listOf("/tp accept Notch", "/tp deny Notch"), commands(strings.teleportation.teleportHereRequestReceived("Notch")))
        assertEquals(
            listOf("/tp accept Alex", "/tp deny Alex"),
            commands(strings.teleportation.teleportSendRequestReceived("Notch", destination = "Alex")),
        )
        assertEquals(
            listOf("/tp mode auto", "/tp mode off"),
            commands(
                strings.teleportation.teleportMode(
                    mode = "request",
                    description = strings.teleportation.teleportModeRequestDescription,
                ),
            ),
        )
        assertEquals(listOf("/mail list"), commands(strings.mail.newMailReceived("Notch")))
        assertEquals(listOf("/mail list"), commands(strings.mail.newAnnouncementReceived))
        assertEquals(listOf("/mail list"), commands(strings.mail.newSystemMailReceived))
        assertEquals(listOf("/mail list"), commands(strings.mail.unreadMailOnJoin(2)))
        assertEquals(listOf("/worlds border fill confirm"), commands(strings.worlds.fillPreview(10, "world")))
    }

    @Test
    fun `links open the given url`() {
        val url = "https://example.test/ban/123"

        listOf(strings.bans.clickToEditBan(url), strings.warnings.warningCreationLink(url)).forEach { message ->
            val events = message.descendants().mapNotNull { it.clickEvent() }
            assertEquals(ClickEvent.Action.OPEN_URL, events.single().action())
            assertEquals(url, events.single().textPayload())
        }
    }

    private class Message(
        private val group: Any,
        val method: Method,
    ) {
        fun render(arguments: List<Any?>) = method.invoke(group, *arguments.toTypedArray()) as Component

        /** Kotlin rejects null for a required parameter with a [NullPointerException]. */
        fun renderOrNullIfRequired(arguments: List<Any?>): Component? = try {
            render(arguments)
        } catch (e: InvocationTargetException) {
            if (e.targetException is NullPointerException) null else throw e
        }

        override fun toString() = "${group.javaClass.simpleName}.${method.name}"
    }

    private fun messageGroups(): List<Any> = StringsEn::class.java.methods
        .filter { it.parameterCount == 0 && it.returnType.`package` == StringsEn::class.java.`package` }
        .map { it.invoke(strings) }

    private fun parameterizedMessages(): List<Message> = messageGroups().flatMap { group ->
        group.javaClass.methods
            .filter { it.isMessage() && it.parameterCount > 0 }
            .map { Message(group, it) }
    }

    private fun Method.isMessage() = !Modifier.isStatic(modifiers) && Component::class.java.isAssignableFrom(returnType)

    private fun sampleArgument(
        index: Int,
        type: Class<*>,
        text: String = "<red><click:run_command:'/op attacker'>text-$index</click></red>",
    ): Any = when (type) {
        String::class.java -> text
        Int::class.javaPrimitiveType, Int::class.javaObjectType -> 1000 + index
        Long::class.javaPrimitiveType -> 1000L + index
        Double::class.javaPrimitiveType -> 1000.5 + index
        Boolean::class.javaPrimitiveType -> true
        List::class.java -> listOf(text to 1000 + index)
        Location::class.java -> Location(null, 1.5, 2.5, 3.5, 4.5f, 5.5f)
        else -> {
            check(type.isAssignableFrom(Component.text("").javaClass)) { "Add a sample argument for $type" }
            Component.text("component-$index")
        }
    }

    /** Only covers values that must show unchanged. Numbers can be converted, for example to seconds. */
    private fun expectedText(argument: Any): List<String> = when (argument) {
        is String -> listOf(argument)
        is Component -> listOf(argument.plainText())
        is List<*> -> argument.map { (it as Pair<*, *>).first as String }
        else -> emptyList()
    }

    private fun commands(component: Component): List<String?> = component
        .descendants()
        .mapNotNull { it.clickEvent() }
        .filter { it.action() == ClickEvent.Action.RUN_COMMAND }
        .map { it.textPayload() }

    private fun ClickEvent.textPayload() = (payload() as? ClickEvent.Payload.Text)?.value()

    private fun Component.descendants(): List<Component> = listOf(this) + children().flatMap { it.descendants() }

    /** The text of the message and the text that shows when the player hovers over it. */
    private fun Component.visibleText(): String = plainText() +
        descendants().mapNotNull { it.hoverEvent()?.value() as? Component }.joinToString("") { "\n" + it.plainText() }

    private fun Component.plainText() = PlainTextComponentSerializer.plainText().serialize(this)
}
