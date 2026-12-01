package com.prog2.frontend.ui.components

import kotlin.time.Clock

/**
 * Zona horaria con la que el servicio informa las horas locales de atención y con
 * la que la aplicación presenta sus fechas. Los instantes UTC del contrato se
 * convierten a esta misma zona para no mezclar dos convenciones en pantalla.
 */
internal const val ATTENTION_TIME_ZONE = "America/Argentina/Buenos_Aires"

internal data class AvailabilityDay(val date: String, val label: String)

/** Fechas en la zona de atención. Cada plataforma provee su implementación. */
internal interface AttentionDates {
    /** Genera cuatro días desde la fecha indicada o desde hoy en la zona de atención. */
    fun availabilityDays(
        start: String,
        offset: Int = 0,
        nowMillis: Long = Clock.System.now().toEpochMilliseconds(),
    ): List<AvailabilityDay>

    /**
     * Convierte un instante ISO-8601 (`2026-11-09T15:30:00Z`) a `DD/MM/AAAA · HH:mm` en
     * [timeZone]. Devuelve `null` si el valor no es un instante interpretable, de modo
     * que el llamador no invente una hora.
     */
    fun formatInstantInZone(value: String, timeZone: String): String?
}

internal expect val attentionDates: AttentionDates
