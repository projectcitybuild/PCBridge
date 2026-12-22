package com.projectcitybuild.pcbridge.core.validation

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class ValidationTest {
    @Test
    fun `validateAll reports the errors of every failed validator`() {
        val validators = listOf(
            Validator<String> { ValidationResult.Invalid(listOf(TestError("first"), TestError("second"))) },
            Validator { ValidationResult.Valid(Unit) },
            Validator { input -> ValidationResult.Invalid(listOf(TestError(input))) },
        )

        assertEquals(
            ValidationResult.Invalid(listOf(TestError("first"), TestError("second"), TestError("input"))),
            validateAll("input", validators),
        )
    }

    @Test
    fun `flatMap does not run the next step after a failed validation`() {
        val invalid: ValidationResult<Int> = ValidationResult.Invalid(listOf(TestError("invalid")))
        var ranNextStep = false

        val result = invalid.flatMap {
            ranNextStep = true
            ValidationResult.Valid(it)
        }

        assertEquals(invalid, result)
        assertFalse(ranNextStep)
    }

    @Test
    fun `an invalid result must explain why it is invalid`() {
        assertThrows<IllegalArgumentException> { ValidationResult.Invalid(emptyList()) }
    }

    private data class TestError(
        val message: String,
    ) : ValidationError
}
