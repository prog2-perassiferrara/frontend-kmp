package com.prog2.frontend.availability

/**
 * Fallos presentables de la consulta de disponibilidad; no conservan cuerpos HTTP
 * ni detalles internos de Turnos.
 */
enum class AvailabilityError(val message: String) {
    INVALID_QUERY("Revisá la fecha: no es válida. Elegí una fecha desde hoy."),
    PROFESSIONAL_UNAVAILABLE("El profesional no está habilitado para consultar horarios. Volvé a la búsqueda."),
    NOT_FOUND("El profesional ya no está disponible. Volvé a la búsqueda."),
    UNAVAILABLE("No se pudo obtener la disponibilidad. Volvé a tocar el día."),
}

/** Propaga un fallo conocido de disponibilidad sin conservar la respuesta original. */
class AvailabilityException(val error: AvailabilityError) : Exception(error.message)
