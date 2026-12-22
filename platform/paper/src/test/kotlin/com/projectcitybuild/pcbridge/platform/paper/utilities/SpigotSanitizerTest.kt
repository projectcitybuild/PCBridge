package com.projectcitybuild.pcbridge.platform.paper.utilities

import java.net.InetAddress
import org.junit.jupiter.api.Assertions
import org.junit.jupiter.api.Test

class SpigotSanitizerTest {
    @Test
    fun `sanitize ip should strip slashes and ports`() {
        arrayOf(
            "127.0.0.1",
            "/127.0.0.1",
            "/127.0.0.1:12345",
        ).forEach {
            val sanitized = SpigotSanitizer.ipAddress(it)
            Assertions.assertEquals("127.0.0.1", sanitized)
        }
    }

    @Test
    fun `equal IPv6 addresses have the same sanitized text`() {
        val expected = InetAddress.getByName("2001:db8::1").hostAddress

        listOf(
            "2001:db8::1",
            "2001:DB8:0:0:0:0:0:1",
            "/[2001:db8::1]:12345",
            "[2001:db8::1]",
        ).forEach {
            Assertions.assertEquals(expected, SpigotSanitizer.ipAddress(it), it)
        }
    }

    @Test
    fun `text that is not an IP address does not cause a failure`() {
        listOf("", "localhost", "not:an:ip").forEach {
            Assertions.assertEquals(it, SpigotSanitizer.ipAddress(it))
        }
    }
}
