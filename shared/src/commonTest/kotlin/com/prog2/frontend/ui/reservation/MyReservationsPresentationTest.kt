package com.prog2.frontend.ui.reservation

import com.prog2.frontend.reservation.data.ReservationProcess
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import com.prog2.frontend.ui.reservation.MyReservationsPresentation.reservationStateLabel
import com.prog2.frontend.ui.reservation.MyReservationsPresentation.reservationProfessional
import com.prog2.frontend.ui.reservation.MyReservationsPresentation.reservationSchedule
import com.prog2.frontend.ui.reservation.MyReservationsPresentation.reservationCancellationNotice

class MyReservationsPresentationTest {
    @Test
    fun knownStatesAreTranslatedAndUnknownStatesStayPending() {
        assertEquals("Confirmada", reservationStateLabel("CONFIRMED"))
        assertEquals("Cancelada", reservationStateLabel("CANCELLED"))
        assertEquals("Fallida", reservationStateLabel("FAILED"))
        assertEquals("Vencida", reservationStateLabel("EXPIRED"))
        assertEquals("Pendiente", reservationStateLabel("WAITING_FOR_PHONE"))
    }

    @Test
    fun aMissingHistoricalNameIsReplacedWithoutInventingIt() {
        assertEquals("Ana Paredes", reservationProfessional(process(professionalFirstName = "Ana")))
        assertEquals(
            "Profesional sin nombre registrado",
            reservationProfessional(process(professionalFirstName = null)),
        )
    }

    @Test
    fun theScheduleShowsTheInformedDateInAReadableFormat() {
        assertEquals("10/11/2026 · 14:00", reservationSchedule(process()))
    }

    @Test
    fun onlyACancelledReservationProducesANotice() {
        assertNull(reservationCancellationNotice(process()))
        assertEquals(
            "Tu turno fue cancelado.",
            reservationCancellationNotice(process(state = "CANCELLED")),
        )
    }

    private fun process(
        state: String = "CONFIRMED",
        professionalFirstName: String? = "Luciana",
    ) = ReservationProcess(
        id = "0fe8784f-beea-45c5-a886-29b17023f806",
        professionalId = 218,
        date = "2026-11-10",
        startTime = "14:00:00",
        state = state,
        expiresAt = null,
        reasonCode = null,
        requiredField = null,
        canSubmitPhone = false,
        professionalFirstName = professionalFirstName,
        professionalLastName = if (professionalFirstName == null) null else "Paredes",
    )
}
