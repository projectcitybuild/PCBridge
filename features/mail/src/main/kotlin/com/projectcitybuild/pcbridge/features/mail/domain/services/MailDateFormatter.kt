package com.projectcitybuild.pcbridge.features.mail.domain.services

import com.projectcitybuild.pcbridge.core.datetime.services.DateTimeFormatter
import com.projectcitybuild.pcbridge.core.l10n.l10n
import java.time.Instant
import java.time.format.DateTimeParseException
import java.time.format.FormatStyle

class MailDateFormatter(
    private val dateTimeFormatter: DateTimeFormatter,
) {
    /**
     * Converts an ISO-8601 UTC timestamp from the PCB API to a localized date
     */
    fun format(timestamp: String?): String {
        if (timestamp == null) return l10n.mail.unknownReceivedAt

        return try {
            dateTimeFormatter.convert(
                timestampInSeconds = Instant.parse(timestamp).epochSecond,
                formatStyle = FormatStyle.SHORT,
            )
        } catch (_: DateTimeParseException) {
            l10n.mail.unknownReceivedAt
        }
    }
}
