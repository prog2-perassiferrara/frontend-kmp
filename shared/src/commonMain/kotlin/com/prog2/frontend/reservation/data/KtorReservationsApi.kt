package com.prog2.frontend.reservation.data

import com.prog2.frontend.network.ApiResponse
import com.prog2.frontend.network.apiJson
import com.prog2.frontend.network.AuthenticatedApiClient
import com.prog2.frontend.network.Backend
import com.prog2.frontend.reservation.ReservationException
import com.prog2.frontend.reservation.ReservationFailure
import com.prog2.frontend.session.SessionError
import com.prog2.frontend.session.SessionException
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import com.prog2.frontend.network.ApiJson.withApiFallback

/**
 * Consume los contratos de reservas propias de Turnos con el cliente autenticado.
 * Solo interpreta HTTP, `code` y `processId`; el 401 lo resuelve ese cliente y no
 * se reproduce la máquina de estados del backend.
 */
class KtorReservationsApi(private val api: AuthenticatedApiClient) : ReservationsApi {
    override suspend fun start(request: StartReservation): ReservationProcess =
        postProcess("/api/reservation-processes", START_UNCERTAIN, apiJson.encodeToString(request), ::startFailure)

    override suspend fun process(processId: String): ReservationProcess {
        if (!PROCESS_ID.matches(processId)) throw notFound()
        val response = call(READ_UNCERTAIN) {
            api.get(Backend.TURNOS, "/api/reservation-processes/$processId")
        }
        if (response.status != 200) throw processFailure(response)
        return decodeProcess(response, READ_UNCERTAIN)
    }

    override suspend fun reservations(page: Int, size: Int): OwnReservationsPage {
        val response = call(LIST_UNCERTAIN) {
            api.get(
                Backend.TURNOS,
                "/api/reservations",
                mapOf("page" to page.toString(), "size" to size.toString()),
            )
        }
        if (response.status != 200) throw uncertain(LIST_UNCERTAIN)
        return withApiFallback({ throw uncertain(LIST_UNCERTAIN) }) {
            apiJson.decodeFromString<OwnReservationsResponse>(response.body).toPage()
        }
    }

    /**
     * El POST no lleva cuerpo. Turnos responde `200` con la reserva cancelada. Si el resultado
     * es incierto responde `503` y la cancelación puede repetirse.
     */
    override suspend fun cancel(processId: String): ReservationProcess {
        if (!PROCESS_ID.matches(processId)) throw notFound()
        return postProcess("/api/reservation-processes/$processId/cancel", CANCEL_UNCERTAIN, onError = ::cancelFailure)
    }

    override suspend fun submitPhone(processId: String, request: SubmitPhone): ReservationProcess {
        if (!PROCESS_ID.matches(processId)) throw notFound()
        return postProcess(
            "/api/reservation-processes/$processId/phone", PHONE_UNCERTAIN, apiJson.encodeToString(request), ::phoneFailure,
        )
    }

    private suspend fun postProcess(
        path: String,
        message: String,
        body: String? = null,
        onError: (ApiResponse) -> ReservationException,
    ): ReservationProcess {
        val response = call(message) { api.post(Backend.TURNOS, path, body) }
        if (response.status != 200 && response.status != 202) throw onError(response)
        return decodeProcess(response, message)
    }

    /**
     * Un `code` conocido es un rechazo presentable. El `processId` del problema se
     * conserva para consultar ese proceso; no se interpreta como éxito.
     */
    private fun startFailure(response: ApiResponse): ReservationException {
        val problem = response.problem
        val processId = problem?.processId
        return when (problem?.code) {
            "INVALID_RESERVATION_SELECTION" -> rejected("La selección dejó de ser válida.", processId)
            "PROFILE_NOT_RESERVABLE" -> rejected("El perfil no permite iniciar reservas.", processId)
            "ACTIVE_RESERVATION_PROCESS" -> rejected("Turnos informó una solicitud pendiente.", processId)
            "REQUEST_ID_CONFLICT" -> rejected("La solicitud no coincide con la ya registrada.", processId)
            "SLOT_NOT_AVAILABLE" -> rejected("El horario dejó de estar disponible.", processId)
            "HOLD_EXPIRED" -> rejected("Se venció el tiempo para completar la reserva.", processId)
            "CONFIRMATION_REJECTED" -> rejected("No se pudo confirmar la reserva.", processId)
            "ACCESS_DENIED" -> rejected("No tenés permiso para iniciar esta reserva.", processId)
            // Turnos los informa antes de registrar la solicitud: no hay un resultado que averiguar.
            "CATALOG_UNAVAILABLE", "OCCUPANCIES_UNAVAILABLE" ->
                rejected("No se pudo comprobar el horario. La solicitud no se registró; volvé a intentarlo.", processId)
            else -> when {
                response.status == 403 -> rejected("No tenés permiso para iniciar esta reserva.", processId)
                response.status in 400..499 -> rejected("No pudimos iniciar la reserva.", processId)
                else -> uncertain(START_UNCERTAIN, processId)
            }
        }
    }

    /** Solo el 404 o su código acreditan que el proceso no existe; el resto es incierto. */
    private fun processFailure(response: ApiResponse): ReservationException =
        if (response.status == 404 ||
            response.problem?.code == "RESERVATION_PROCESS_NOT_FOUND"
        ) {
            notFound()
        } else {
            uncertain(READ_UNCERTAIN)
        }

    /**
     * Un `code` conocido del envío es un rechazo presentable. El estado del
     * proceso se contrasta después con `GET`; un `503` o `5xx` no acredita fallo.
     */
    private fun phoneFailure(response: ApiResponse): ReservationException {
        val problem = response.problem
        val processId = problem?.processId
        return when (problem?.code) {
            "INVALID_PHONE_NUMBER" ->
                rejected("El teléfono no tiene un formato válido.", processId)
            "PHONE_NOT_REQUESTED" ->
                rejected("No hace falta enviar el teléfono para esta solicitud.", processId)
            "PHONE_SUBMISSION_ACTIVE" ->
                rejected("Ya hay un envío de teléfono en curso.", processId)
            "PHONE_WINDOW_CLOSED" ->
                rejected("El plazo para enviar el teléfono venció.", processId)
            "REQUEST_ID_CONFLICT" ->
                rejected("El envío no coincide con el ya registrado.", processId)
            "RESERVATION_PROCESS_NOT_FOUND" -> notFound()
            else -> when {
                response.status == 404 -> notFound()
                response.status == 403 ->
                    rejected("No tenés permiso para enviar el teléfono.", processId)
                response.status in 400..499 ->
                    rejected("No pudimos registrar el teléfono.", processId)
                else -> uncertain(PHONE_UNCERTAIN, processId)
            }
        }
    }

    /**
     * Solo el rechazo conocido o la inexistencia se presentan como definitivos.
     * Un `503`, `5xx` o respuesta sin código no acredita que la cancelación no se registró.
     */
    private fun cancelFailure(response: ApiResponse): ReservationException {
        val code = response.problem?.code
        return when {
            response.status == 404 || code == "RESERVATION_PROCESS_NOT_FOUND" -> notFound()
            response.status == 409 || code == "CANCELLATION_NOT_ALLOWED" ->
                rejected("Esta reserva no se puede cancelar.")
            response.status == 403 ->
                rejected("No tenés permiso para cancelar esta reserva.")
            response.status in 400..499 -> rejected("No pudimos cancelar la reserva.")
            else -> uncertain(CANCEL_UNCERTAIN)
        }
    }

    private fun decodeProcess(response: ApiResponse, message: String): ReservationProcess =
        withApiFallback({ throw uncertain(message) }) { apiJson.decodeFromString<ReservationProcess>(response.body) }

    // El transporte no demuestra que la operación no llegó: se informa como incierta.
    private suspend fun <T> call(message: String, block: suspend () -> T): T = try {
        block()
    } catch (failure: SessionException) {
        if (failure.error != SessionError.UNAVAILABLE) throw failure
        throw uncertain(message)
    }

    private fun rejected(message: String, processId: String? = null) =
        ReservationException(ReservationFailure.REJECTED, processId, message)

    private fun notFound() = ReservationException(
        ReservationFailure.NOT_FOUND,
        message = "No encontramos esta solicitud.",
    )

    private fun uncertain(message: String, processId: String? = null) =
        ReservationException(ReservationFailure.UNCERTAIN, processId, message)

    private companion object {
        const val START_UNCERTAIN =
            "No pudimos confirmar si tu solicitud quedó registrada. Pudo haberse registrado."
        const val READ_UNCERTAIN = "No pudimos actualizar el estado de tu solicitud."
        const val LIST_UNCERTAIN = "No pudimos consultar tus reservas."
        const val PHONE_UNCERTAIN =
            "No pudimos confirmar si recibimos tu teléfono. El envío pudo haberse registrado."
        const val CANCEL_UNCERTAIN =
            "No pudimos confirmar si la cancelación se completó. " +
                "Consultá el estado de la reserva antes de reintentarlo."

        val PROCESS_ID = Regex(
            "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$",
        )
    }
}

@Serializable
private class OwnReservationsResponse(
    val pending: ReservationProcess? = null,
    val history: HistoryResponse? = null,
) {
    /** `pending` puede faltar; el historial completo es obligatorio en una respuesta `200`. */
    fun toPage(): OwnReservationsPage {
        val history = history
            ?: throw IllegalStateException("La respuesta no incluyó el historial.")
        return OwnReservationsPage(
            pending = pending,
            content = history.content,
            page = history.page,
            size = history.size,
            totalElements = history.totalElements,
            totalPages = history.totalPages,
        )
    }
}

/** Campos exigidos por el contrato; una página incompleta no equivale a un historial vacío. */
@Serializable
private class HistoryResponse(
    val content: List<ReservationProcess>,
    val page: Int,
    val size: Int,
    val totalElements: Long,
    val totalPages: Int,
)
