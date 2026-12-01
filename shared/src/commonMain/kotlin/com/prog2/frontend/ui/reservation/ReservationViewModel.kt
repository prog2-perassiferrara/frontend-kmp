package com.prog2.frontend.ui.reservation

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.prog2.frontend.reservation.ReservationException
import com.prog2.frontend.reservation.ReservationFailure
import com.prog2.frontend.reservation.data.ReservationProcess
import com.prog2.frontend.reservation.data.ReservationSelection
import com.prog2.frontend.reservation.data.ReservationsApi
import com.prog2.frontend.reservation.data.StartReservation
import com.prog2.frontend.reservation.data.SubmitPhone
import com.prog2.frontend.session.SessionException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.uuid.Uuid

/**
 * Coordina CU-06, CU-07 y CU-08 sobre los contratos de Turnos. Genera una clave
 * por acción, no repite efectos sin verificar y presenta el progreso recibido sin
 * reproducir la máquina de estados del backend.
 */
class ReservationViewModel(
    private val reservations: ReservationsApi,
    private val newRequestId: () -> String = RANDOM_REQUEST_ID,
) : ViewModel() {
    private val mutableState = mutableStateOf(ReservationUiState())
    val state: State<ReservationUiState> = mutableState

    private var job: Job? = null

    fun start(selection: ReservationSelection, onStarted: () -> Unit = {}): Boolean {
        if (!state.value.canStart) return false
        submit(StartReservation(newRequestId(), selection.professionalId, selection.date, selection.startTime), onStarted)
        return true
    }

    /** Al volver a Disponibilidad descarta el aviso de un rechazo anterior. */
    fun clearStartRejection() {
        val current = state.value
        if (current.process == null && current.startRequest == null && current.message != null) {
            mutableState.value = current.copy(message = null)
        }
    }

    fun retryStart(onStarted: () -> Unit = {}) {
        val current = state.value
        val request = current.startRequest ?: return
        if (!current.loading) submit(request, onStarted)
    }

    /** Actualiza el texto del teléfono mientras no haya un envío o verificación en curso. */
    fun changePhone(value: String) {
        val current = mutableState.value
        if (current.phone != PhoneStatus.IDLE) return
        mutableState.value = current.copy(phoneNumber = value, phoneMessage = null)
    }

    /**
     * Envía una sola vez el teléfono ya normalizado. Solo actúa cuando Turnos
     * habilitó el envío; el `requestId` es nuevo para cada intento.
     */
    fun submitPhone() {
        val current = mutableState.value
        val process = current.process ?: return
        if (!current.canSubmitPhone) return
        val phoneNumber = normalizePhone(current.phoneNumber)
        if (phoneNumber == null) {
            mutableState.value = current.copy(phoneMessage = INVALID_PHONE_MESSAGE)
            return
        }
        val requestId = newRequestId()
        mutableState.value = current.copy(
            phone = PhoneStatus.SENDING,
            phoneMessage = null,
            loading = true,
        )
        job?.cancel()
        job = viewModelScope.launch {
            try {
                show(reservations.submitPhone(process.id, SubmitPhone(requestId, phoneNumber)))
                // El teléfono ya viajó; no se conserva el texto enviado.
                mutableState.value = mutableState.value.copy(phoneNumber = "")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: ReservationException) {
                mutableState.value = mutableState.value.copy(
                    loading = false,
                    phone = PhoneStatus.UNCERTAIN,
                    phoneMessage = failure.message,
                )
            } catch (_: SessionException) {
                // App resuelve el cierre o cambio de sesión; no se publica estado ajeno.
            }
        }
    }

    fun refresh() {
        val current = state.value
        val id = current.process?.id ?: return
        if (current.loading) return
        mutableState.value = current.copy(loading = true, message = null)
        job = viewModelScope.launch {
            try {
                show(reservations.process(id))
            } catch (failure: ReservationException) {
                mutableState.value = state.value.copy(loading = false, message = failure.message)
            } catch (_: SessionException) {
                // App descarta el estado privado cuando deja de estar vigente la sesión.
            }
        }
    }

    /**
     * Muestra un proceso ya informado por Turnos, por ejemplo desde Mis reservas,
     * sin repetir la lectura. Cancela una operación anterior para no publicar tarde.
     */
    fun present(process: ReservationProcess) {
        val current = state.value
        if (current.process?.id == process.id && (current.loading || current.phone == PhoneStatus.UNCERTAIN)) return
        job?.cancel()
        job = null
        mutableState.value = ReservationUiState(
            process = process,
            startRequest = current.startRequest?.takeUnless { it.requestId == process.id },
        )
    }

    fun dismiss() {
        val current = state.value
        if (current.process?.isFinal == true) {
            job?.cancel()
            mutableState.value = ReservationUiState(startRequest = current.startRequest)
        }
    }

    /** Descarta el estado temporal al cerrar sesión. Cancela la operación en curso. */
    fun reset() {
        job?.cancel()
        job = null
        mutableState.value = ReservationUiState()
    }

    private fun submit(request: StartReservation, onStarted: () -> Unit) {
        mutableState.value = ReservationUiState(startRequest = request, loading = true)
        job?.cancel()
        job = viewModelScope.launch {
            try {
                val process = reservations.start(request)
                mutableState.value = ReservationUiState(process = process)
                onStarted()
            } catch (failure: ReservationException) {
                mutableState.value = ReservationUiState(
                    startRequest = request.takeIf { failure.failure == ReservationFailure.UNCERTAIN },
                    message = if (failure.processId != null && failure.processId != request.requestId)
                        "${failure.message} Consultá el proceso desde Cuenta." else failure.message,
                )
            } catch (_: SessionException) {
                // App descarta el estado privado cuando deja de estar vigente la sesión.
            }
        }
    }

    private fun show(process: ReservationProcess) {
        val current = state.value
        mutableState.value = current.copy(
            process = process,
            loading = false,
            message = null,
            phone = PhoneStatus.IDLE,
            phoneMessage = null,
        )
    }

    internal companion object {
        private val RANDOM_REQUEST_ID: () -> String = { Uuid.random().toString() }

        /**
         * Regla local equivalente al contrato: quita los separadores permitidos y exige
         * entre 7 y 15 dígitos, conservando el signo y los ceros iniciales.
         *
         * @return teléfono normalizado o `null` si no cumple el contrato.
         */
        fun normalizePhone(value: String): String? = value
            .replace(" ", "")
            .replace("-", "")
            .replace("(", "")
            .replace(")", "")
            .replace(".", "")
            .takeIf { PHONE.matches(it) }

        private val PHONE = Regex("^\\+?[0-9]{7,15}$")

        private const val INVALID_PHONE_MESSAGE =
            "Ingresá un teléfono válido de 7 a 15 dígitos; podés usar +, espacios, guiones, paréntesis o puntos."
    }
}
