package com.prog2.frontend.ui.components

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DatesTest {
    @Test
    fun theUtcInstantIsShownInArgentineTime() {
        assertEquals("09/11/2026 · 12:30", Dates.formatInstant("2026-11-09T15:30:00Z"))
        assertEquals("09/11/2026 · 23:30", Dates.formatInstant("2026-11-10T02:30:00Z"))
        assertEquals("09/11/2026 · 12:30", Dates.formatInstant("2026-11-09T15:30:00.123456Z"))
        assertEquals("09/11/2026 · 12:30", Dates.formatInstant("2026-11-09T15:30:00+00:00"))
    }

    @Test
    fun anUninterpretableValueIsNotInvented() {
        assertNull(Dates.formatInstant("sin-fecha"))
        assertNull(Dates.formatInstant("2026-11-09"))
    }

    @Test
    fun thePickerDayDoesNotShift() {
        val millis = Dates.toPickerMillis("2026-12-07")!!
        assertEquals("2026-12-07", Dates.fromPickerMillis(millis))
    }
}
