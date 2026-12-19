package com.projectcitybuild.pcbridge.core.http.parsing

sealed class ResponseParserError(message: String? = null): Exception(message) {
    class NotFound(message: String?) : ResponseParserError(message)

    class Forbidden(message: String? = null) : ResponseParserError(message)

    class Conflict(message: String?) : ResponseParserError(message)

    class Validation(message: String?) : ResponseParserError(message)
}