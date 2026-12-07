package com.prog2.frontend.ui.components

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.todayIn
import kotlin.time.Clock
import kotlin.time.Instant

/** Fechas en la zona de atención (Argentina), con `kotlinx-datetime` en el código común. */
internal object Dates {
    private val attentionZone = TimeZone.of("America/Argentina/Buenos_Aires")

    /** Hoy en Argentina, como `2026-12-07`. */
    fun today(): String = Clock.System.todayIn(attentionZone).toString()

    // El DatePicker trabaja con la medianoche UTC de cada día: se convierte en UTC
    // para que el día no se corra por la zona del teléfono.
    fun toPickerMillis(date: String): Long? =
        runCatching { LocalDate.parse(date).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds() }.getOrNull()

    fun fromPickerMillis(millis: Long): String =
        Instant.fromEpochMilliseconds(millis).toLocalDateTime(TimeZone.UTC).date.toString()

    /** `2026-11-09T15:30:00Z` → `09/11/2026 · 12:30` en hora argentina; `null` si no es un instante. */
    fun formatInstant(value: String): String? = runCatching {
        val time = Instant.parse(value).toLocalDateTime(attentionZone)
        "${time.day.twoDigits()}/${time.month.ordinal.plus(1).twoDigits()}/${time.year} · " +
            "${time.hour.twoDigits()}:${time.minute.twoDigits()}"
    }.getOrNull()

    private fun Int.twoDigits() = toString().padStart(2, '0')
}
