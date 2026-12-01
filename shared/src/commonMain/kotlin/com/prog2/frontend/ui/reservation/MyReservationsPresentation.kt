package com.prog2.frontend.ui.reservation

import com.prog2.frontend.reservation.data.ReservationProcess
import com.prog2.frontend.ui.components.DatePresentation.displayDate
import com.prog2.frontend.ui.components.DatePresentation.displayTime

/** Textos de «Mis reservas». */
internal object MyReservationsPresentation {
    /** Texto presentable de las reservas consultadas; no deduce estados no informados. */
    fun reservationStateLabel(state: String): String = when (state) {
        "CONFIRMED" -> "Confirmada"
        "CANCELLED" -> "Cancelada"
        "FAILED" -> "Fallida"
        "EXPIRED" -> "Vencida"
        else -> "Pendiente"
    }

    /** Si no se conservó el nombre histórico, se identifica el registro sin inventarlo. */
    fun reservationProfessional(process: ReservationProcess): String =
        process.professionalName.ifBlank { "Profesional sin nombre registrado" }

    /** Fecha y hora local de atención informadas por el servicio. */
    fun reservationSchedule(process: ReservationProcess): String =
        "${displayDate(process.date)} · ${displayTime(process.startTime)}"

    /** Aviso del cierre informado por Turnos. */
    fun reservationCancellationNotice(process: ReservationProcess): String? =
        if (process.state == "CANCELLED") "Tu turno fue cancelado." else null
}
