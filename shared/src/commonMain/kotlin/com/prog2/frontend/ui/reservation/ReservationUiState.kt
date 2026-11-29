package com.prog2.frontend.ui.reservation

import com.prog2.frontend.reservation.data.ReservationProcess
import com.prog2.frontend.reservation.data.StartReservation

/**
 * Estado local del envío de teléfono. `UNCERTAIN` exige verificar el proceso
 * antes de volver a enviar; `SENDING` impide una segunda pulsación.
 */
enum class PhoneStatus { IDLE, SENDING, UNCERTAIN }

/**
 * Estado de CU-06/CU-07/CU-08. El progreso mostrado siempre proviene de Turnos;
 * el intento local y el teléfono viven solo mientras dure el ViewModel.
 */
data class ReservationUiState(
    val process: ReservationProcess? = null,
    val startRequest: StartReservation? = null,
    val loading: Boolean = false,
    val message: String? = null,
    val phoneNumber: String = "",
    val phone: PhoneStatus = PhoneStatus.IDLE,
    val phoneMessage: String? = null,
) {
    /** Turnos decide si queda otro pendiente; el proceso mostrado puede estar desactualizado. */
    val canStart: Boolean
        get() = !loading && startRequest == null

    /**
     * Solo Turnos habilita el envío. `requiredField` informa el requisito, pero
     * un envío activo, el plazo vencido o una operación en curso lo bloquean.
     */
    val canSubmitPhone: Boolean
        get() {
            val current = process ?: return false
            return current.canSubmitPhone &&
                !current.isFinal &&
                phone == PhoneStatus.IDLE &&
                !loading
        }

    /** El teléfono es un dato personal; no se incluye en representaciones de texto. */
    override fun toString(): String =
        "ReservationUiState(process=$process, startRequestId=${startRequest?.requestId}, " +
            "loading=$loading, phone=$phone)"
}
