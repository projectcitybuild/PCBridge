package com.projectcitybuild.pcbridge.platform.paper.utilities

import com.google.common.net.InetAddresses

class SpigotSanitizer private constructor() {
    companion object {
        /**
         * Sanitizes an IP provided by a Spigot server by
         * stripping out slashes and the port if it exists
         *
         * eg. /127.0.0.1:1234 becomes 127.0.0.1
         *
         * An IPv6 address can have more than one text form. The result has the
         * same form as [java.net.InetAddress.getHostAddress], so that you can
         * compare the two.
         */
        fun ipAddress(ip: String): String {
            val address = ip.replace("/", "")
            val host = when {
                // eg. [2001:db8::1]:1234
                address.startsWith("[") -> address.removePrefix("[").substringBefore("]")
                // Only an IPv6 address has more than one colon
                address.count { it == ':' } == 1 -> address.substringBefore(":")
                else -> address
            }
            // InetAddresses does not do a DNS lookup, but InetAddress can
            return if (InetAddresses.isInetAddress(host)) {
                InetAddresses.forString(host).hostAddress
            } else {
                host
            }
        }
    }
}
