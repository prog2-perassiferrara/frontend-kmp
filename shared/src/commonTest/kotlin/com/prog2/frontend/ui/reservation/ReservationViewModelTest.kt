package com.prog2.frontend.ui.reservation

import androidx.lifecycle.ViewModelStore
import com.prog2.frontend.reservation.ReservationException
import com.prog2.frontend.reservation.ReservationFailure
import com.prog2.frontend.reservation.data.OwnReservationsPage
import com.prog2.frontend.reservation.data.ReservationProcess
import com.prog2.frontend.reservation.data.ReservationSelection
import com.prog2.frontend.reservation.data.ReservationsApi
import com.prog2.frontend.reservation.data.StartReservation
import com.prog2.frontend.reservation.data.SubmitPhone
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ReservationViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val owners = mutableListOf<ViewModelStore>()

    private val selection = ReservationSelection(
        professionalId = 201,
        date = "2026-11-09",
        startTime = "12:30:00",
    )

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterTest
    fun tearDown() {
        owners.forEach { it.clear() }
        Dispatchers.resetMain()
    }

    private fun viewModel(api: ReservationsApi, vararg requestIds: String): ReservationViewModel {
        val ids = requestIds.ifEmpty { arrayOf(REQUEST_ID) }
        var index = 0
        return ReservationViewModel(api) { ids[minOf(index++, ids.lastIndex)] }.also {
            owners += ViewModelStore().apply { put("reservation", it) }
        }
    }

    private fun process(
        id: String = REQUEST_ID,
        state: String = "HOLD_PENDING",
        requiredField: String? = null,
        canSubmitPhone: Boolean = false,
    ) = ReservationProcess(
        id = id,
        professionalId = 201,
        date = "2026-11-09",
        startTime = "12:30:00",
        state = state,
        expiresAt = "2026-11-09T15:30:00Z",
        reasonCode = null,
        requiredField = requiredField,
        canSubmitPhone = canSubmitPhone,
        professionalFirstName = "Ana",
        professionalLastName = "Torres",
    )

    @Test
    fun leavingAConfirmedProcessAllowsANewSelectionWithANewRequestId() = runTest(dispatcher) {
        val api = FakeApi()
        val secondId = "3907a6f1-e2e3-4ba0-bbf4-d72192013999"
        api.onStart = { request -> process(id = request.requestId, state = "CONFIRMED") }
        val vm = viewModel(api, REQUEST_ID, secondId)
        vm.start(selection)
        runCurrent()
        assertEquals("CONFIRMED", vm.state.value.process?.state)

        // La salida del proceso, también por Atrás, ejecuta esta limpieza.
        vm.dismiss()
        val anotherSelection = selection.copy(startTime = "13:30:00")
        vm.start(anotherSelection)
        runCurrent()

        assertEquals(listOf(REQUEST_ID, secondId), api.starts.map { it.requestId })
        assertEquals("13:30:00", api.starts.last().startTime)
        assertEquals(secondId, vm.state.value.process?.id)
    }

    @Test
    fun aCachedPendingProcessDoesNotBlockStartingAnotherReservation() = runTest(dispatcher) {
        val api = FakeApi()
        val secondId = "3907a6f1-e2e3-4ba0-bbf4-d72192013999"
        val vm = viewModel(api, secondId)
        vm.present(process(state = "WAITING_FOR_RESULT"))
        vm.dismiss()

        // El resultado del teléfono y su cancelación pueden haber llegado en Cuenta.
        assertTrue(vm.start(selection.copy(startTime = "13:30:00")))
        runCurrent()

        assertEquals(secondId, api.starts.single().requestId)
        assertEquals("13:30:00", api.starts.single().startTime)
        assertEquals(secondId, vm.state.value.process?.id)
    }

    @Test
    fun anUncertainRequestStillBlocksStartingAnotherReservation() = runTest(dispatcher) {
        val uncertainApi = FakeApi()
        uncertainApi.onStart = { throw uncertain(START_MESSAGE) }
        val uncertain = viewModel(uncertainApi)
        uncertain.start(selection)
        runCurrent()
        uncertain.dismiss()
        uncertain.start(selection.copy(startTime = "13:30:00"))
        runCurrent()
        assertEquals(1, uncertainApi.starts.size)
        assertFalse(uncertain.state.value.loading)
        assertEquals(REQUEST_ID, uncertain.state.value.startRequest?.requestId)
    }

    @Test
    fun startSendsTheSelectionOnceAndShowsTheReportedProcess() = runTest(dispatcher) {
        val api = FakeApi()
        val vm = viewModel(api)

        vm.start(selection)
        assertTrue(vm.state.value.loading)
        assertNull(vm.state.value.process)
        // El identificador de la acción existe antes de la respuesta y no cambia.
        assertEquals(REQUEST_ID, vm.state.value.startRequest?.requestId)
        runCurrent()

        val started = vm.state.value
        assertEquals(process(), started.process)
        assertFalse(started.loading)
        assertNull(started.startRequest)
        assertEquals(1, api.starts.size)
        assertEquals(REQUEST_ID, api.starts.single().requestId)
        assertEquals(201, api.starts.single().professionalId)
        assertEquals("2026-11-09", api.starts.single().date)
        assertEquals("12:30:00", api.starts.single().startTime)
    }

    @Test
    fun aSecondStartWhileTheRequestIsInFlightDoesNotSendAnotherOne() = runTest(dispatcher) {
        val api = FakeApi()
        val response = CompletableDeferred<ReservationProcess>()
        api.onStart = { response.await() }
        val vm = viewModel(api)

        vm.start(selection)
        runCurrent()
        vm.start(selection)
        runCurrent()
        assertEquals(1, api.starts.size)
        assertTrue(vm.state.value.loading)

        response.complete(process())
        runCurrent()
        assertEquals(process(), vm.state.value.process)
        assertEquals(1, api.starts.size)
    }

    @Test
    fun aKnownRejectionIsPresentedWithoutRepeatingTheStart() = runTest(dispatcher) {
        val api = FakeApi()
        api.onStart = { throw rejected("El horario dejó de estar disponible.") }
        val vm = viewModel(api)

        vm.start(selection)
        runCurrent()

        val state = vm.state.value
        assertNull(state.process)
        assertNull(state.startRequest)
        assertEquals("El horario dejó de estar disponible.", state.message)
        assertEquals(1, api.starts.size)
        assertEquals(0, api.processes.size)
    }

    @Test
    fun aDifferentPendingProcessIsLeftForAccountWithoutReadingIt() = runTest(dispatcher) {
        val api = FakeApi()
        api.onStart = { throw rejected("Ya tenés un pendiente.", "other") }
        val vm = viewModel(api)
        var opened = false

        vm.start(selection) { opened = true }
        runCurrent()

        assertFalse(opened)
        assertNull(vm.state.value.startRequest)
        assertNull(vm.state.value.process)
        assertTrue(api.processes.isEmpty())
        assertTrue(vm.state.value.message.orEmpty().contains("Cuenta"))
        vm.clearStartRejection()
        assertNull(vm.state.value.message)
    }

    @Test
    fun ownPendingRecoveredFromAccountClearsUncertainStart() = runTest(dispatcher) {
        val api = FakeApi()
        api.onStart = { throw uncertain(START_MESSAGE) }
        val vm = viewModel(api)
        vm.start(selection)
        runCurrent()
        assertEquals(REQUEST_ID, vm.state.value.startRequest?.requestId)

        vm.present(process(state = "WAITING_FOR_RESULT"))
        vm.dismiss()

        assertEquals(REQUEST_ID, vm.state.value.process?.id)
        assertNull(vm.state.value.startRequest)
        assertTrue(vm.state.value.canStart)
    }

    @Test
    fun retryRepostsTheSamePayloadAndOpensOnlyAfterSuccess() = runTest(dispatcher) {
        val api = FakeApi()
        api.onStart = { throw uncertain(START_MESSAGE) }
        val vm = viewModel(api)
        var opened = 0

        vm.start(selection) { opened++ }
        assertEquals(0, opened)
        runCurrent()
        assertEquals(0, opened)
        assertFalse(vm.state.value.loading)
        vm.clearStartRejection()
        assertEquals(START_MESSAGE, vm.state.value.message)
        assertEquals(api.starts.single(), vm.state.value.startRequest)
        assertFalse(vm.start(selection.copy(startTime = "13:30:00")))

        api.onStart = { process() }
        vm.retryStart { opened++ }
        runCurrent()

        assertEquals(1, opened)
        assertEquals(2, api.starts.size)
        assertEquals(api.starts.first(), api.starts.last())
        assertTrue(api.processes.isEmpty())
        assertEquals(process(), vm.state.value.process)
        assertNull(vm.state.value.startRequest)
    }

    @Test
    fun aPendingProcessRemainsInStateAfterDismiss() = runTest(dispatcher) {
        val api = FakeApi()
        val vm = viewModel(api)
        vm.present(process())
        runCurrent()

        vm.dismiss()

        assertEquals(process(), vm.state.value.process)
        assertEquals(0, api.processes.size)

        vm.refresh()
        runCurrent()
        assertEquals(listOf(REQUEST_ID), api.processes)
    }

    @Test
    fun presentingAReportedProcessShowsItWithoutReadingItAgain() = runTest(dispatcher) {
        val api = FakeApi()
        val vm = viewModel(api)
        val reported = process(state = "CONFIRMED")

        vm.present(reported)
        runCurrent()

        assertEquals(reported, vm.state.value.process)
        assertTrue(api.processes.isEmpty())
    }

    @Test
    fun dismissDoesNotCancelAnInFlightStart() = runTest(dispatcher) {
        val api = FakeApi()
        val response = CompletableDeferred<ReservationProcess>()
        api.onStart = { response.await() }
        val vm = viewModel(api)

        vm.start(selection)
        runCurrent()
        vm.dismiss()
        assertTrue(vm.state.value.loading)

        response.complete(process())
        runCurrent()
        assertEquals(process(), vm.state.value.process)
    }

    @Test
    fun aFailedRefreshKeepsTheLastReportedProcess() = runTest(dispatcher) {
        val api = FakeApi()
        val vm = viewModel(api)
        vm.present(process())
        runCurrent()

        api.onProcess = { throw uncertain(READ_MESSAGE) }
        vm.refresh()
        runCurrent()

        val state = vm.state.value
        assertEquals(process(), state.process)
        assertEquals(READ_MESSAGE, state.message)
        assertFalse(state.loading)
    }

    @Test
    fun thePhoneRequirementAloneDoesNotEnableTheSubmission() = runTest(dispatcher) {
        val api = FakeApi()
        val vm = viewModel(api)
        vm.present(process(state = "WAITING_FOR_PHONE", requiredField = "PHONE_NUMBER", canSubmitPhone = false))
        runCurrent()

        val current = assertNotNull(vm.state.value.process)
        assertEquals("PHONE_NUMBER", current.requiredField)
        assertFalse(vm.state.value.canSubmitPhone)

        vm.changePhone(PHONE)
        vm.submitPhone()
        runCurrent()
        assertEquals(0, api.phoneSubmissions.size)
    }

    @Test
    fun thePhoneFormOpensOnlyWhenTurnosEnablesTheSubmission() = runTest(dispatcher) {
        val api = FakeApi()
        val vm = viewModel(api)
        vm.present(process(state = "WAITING_FOR_PHONE", requiredField = "PHONE_NUMBER", canSubmitPhone = true))
        runCurrent()

        assertTrue(vm.state.value.canSubmitPhone)
        assertEquals("", vm.state.value.phoneNumber)
        assertEquals(PhoneStatus.IDLE, vm.state.value.phone)
    }

    @Test
    fun submittingThePhoneSendsItOnceNormalizedAndShowsTheReportedProcess() = runTest(dispatcher) {
        val api = FakeApi()
        api.onPhone = { _, _ ->
            process(state = "PHONE_QUEUED", requiredField = "PHONE_NUMBER", canSubmitPhone = false)
        }
        val vm = viewModel(api, PHONE_REQUEST_ID)
        vm.present(process(state = "WAITING_FOR_PHONE", requiredField = "PHONE_NUMBER", canSubmitPhone = true))
        runCurrent()

        vm.changePhone("+54 9 11 5555-1234")
        vm.submitPhone()
        assertEquals(PhoneStatus.SENDING, vm.state.value.phone)
        assertFalse(vm.state.value.canSubmitPhone)
        runCurrent()

        val (processId, request) = api.phoneSubmissions.single()
        assertEquals(REQUEST_ID, processId)
        assertEquals(PHONE_REQUEST_ID, request.requestId)
        assertEquals("+5491155551234", request.phoneNumber)
        val state = vm.state.value
        assertEquals("PHONE_QUEUED", state.process?.state)
        assertEquals("", state.phoneNumber)
        assertEquals(PhoneStatus.IDLE, state.phone)
        assertFalse(state.canSubmitPhone)
    }

    @Test
    fun aSecondPhoneSubmitWhileTheRequestIsInFlightDoesNotSendAnotherOne() = runTest(dispatcher) {
        val api = FakeApi()
        val pending = CompletableDeferred<ReservationProcess>()
        api.onPhone = { _, _ -> pending.await() }
        val vm = viewModel(api, PHONE_REQUEST_ID)
        vm.present(process(state = "WAITING_FOR_PHONE", requiredField = "PHONE_NUMBER", canSubmitPhone = true))
        runCurrent()
        vm.changePhone(PHONE)

        vm.submitPhone()
        runCurrent()
        vm.submitPhone()
        runCurrent()
        assertEquals(1, api.phoneSubmissions.size)
        assertEquals(PhoneStatus.SENDING, vm.state.value.phone)

        pending.complete(process(state = "PHONE_QUEUED", canSubmitPhone = false))
        runCurrent()
        assertEquals("PHONE_QUEUED", vm.state.value.process?.state)
    }

    @Test
    fun anInvalidPhoneIsNotSentAndCanBeCorrected() = runTest(dispatcher) {
        val api = FakeApi()
        val vm = viewModel(api, PHONE_REQUEST_ID)
        vm.present(process(state = "WAITING_FOR_PHONE", requiredField = "PHONE_NUMBER", canSubmitPhone = true))
        runCurrent()

        vm.changePhone("12ab")
        vm.submitPhone()
        runCurrent()
        assertEquals(0, api.phoneSubmissions.size)
        assertNotNull(vm.state.value.phoneMessage)
        assertTrue(vm.state.value.canSubmitPhone)

        vm.changePhone(PHONE)
        assertNull(vm.state.value.phoneMessage)
        vm.submitPhone()
        runCurrent()
        assertEquals(1, api.phoneSubmissions.size)
    }

    @Test
    fun aRejectedPhoneIsReconciledAndAllowsCorrection() = runTest(dispatcher) {
        val api = FakeApi()
        api.onPhone = { _, _ ->
            throw rejected("El plazo para enviar el teléfono venció.", processId = REQUEST_ID)
        }
        api.onProcess = {
            process(state = "WAITING_FOR_PHONE", requiredField = "PHONE_NUMBER", canSubmitPhone = true)
        }
        val vm = viewModel(api, PHONE_REQUEST_ID, PHONE_REQUEST_ID_2)
        vm.present(process(state = "WAITING_FOR_PHONE", requiredField = "PHONE_NUMBER", canSubmitPhone = true))
        runCurrent()
        vm.changePhone(PHONE)
        vm.submitPhone()
        runCurrent()

        assertTrue(api.processes.isEmpty())
        assertEquals("El plazo para enviar el teléfono venció.", vm.state.value.phoneMessage)
        vm.refresh()
        runCurrent()
        assertEquals(listOf(REQUEST_ID), api.processes)
        assertEquals(PhoneStatus.IDLE, vm.state.value.phone)
        assertTrue(vm.state.value.canSubmitPhone)

        vm.changePhone(PHONE)
        vm.submitPhone()
        runCurrent()
        assertEquals(
            listOf(PHONE_REQUEST_ID, PHONE_REQUEST_ID_2),
            api.phoneSubmissions.map { it.second.requestId },
        )
    }

    @Test
    fun anUncertainPhoneIsNotRepeatedUntilTheStateIsVerified() = runTest(dispatcher) {
        val api = FakeApi()
        api.onPhone = { _, _ -> throw uncertain(PHONE_UNCERTAIN_MESSAGE) }
        val vm = viewModel(api, PHONE_REQUEST_ID)
        vm.present(process(state = "WAITING_FOR_PHONE", requiredField = "PHONE_NUMBER", canSubmitPhone = true))
        runCurrent()
        vm.changePhone(PHONE)
        vm.submitPhone()
        runCurrent()

        assertEquals(PhoneStatus.UNCERTAIN, vm.state.value.phone)
        assertEquals(1, api.phoneSubmissions.size)
        vm.submitPhone()
        runCurrent()
        assertEquals(1, api.phoneSubmissions.size)
        assertFalse(vm.state.value.canSubmitPhone)

        api.onProcess = { process(state = "PHONE_QUEUED", canSubmitPhone = false) }
        vm.refresh()
        runCurrent()
        assertEquals(listOf(REQUEST_ID), api.processes)
        assertEquals("PHONE_QUEUED", vm.state.value.process?.state)
        assertEquals(PhoneStatus.IDLE, vm.state.value.phone)
        assertFalse(vm.state.value.canSubmitPhone)
    }

    @Test
    fun verifyingAnUnrecordedPhoneAllowsARetryWithANewRequestId() = runTest(dispatcher) {
        val api = FakeApi()
        api.onPhone = { _, _ -> throw uncertain(PHONE_UNCERTAIN_MESSAGE) }
        val vm = viewModel(api, PHONE_REQUEST_ID, PHONE_REQUEST_ID_2)
        vm.present(process(state = "WAITING_FOR_PHONE", requiredField = "PHONE_NUMBER", canSubmitPhone = true))
        runCurrent()
        vm.changePhone(PHONE)
        vm.submitPhone()
        runCurrent()

        // El GET no encuentra un envío activo: Turnos sigue habilitando el formulario.
        api.onProcess = {
            process(state = "WAITING_FOR_PHONE", requiredField = "PHONE_NUMBER", canSubmitPhone = true)
        }
        vm.refresh()
        runCurrent()
        assertTrue(vm.state.value.canSubmitPhone)

        vm.changePhone(PHONE)
        vm.submitPhone()
        runCurrent()
        assertEquals(
            listOf(PHONE_REQUEST_ID, PHONE_REQUEST_ID_2),
            api.phoneSubmissions.map { it.second.requestId },
        )
    }

    @Test
    fun aNotFoundPhoneBlocksResendingUntilTheStateIsVerified() = runTest(dispatcher) {
        val api = FakeApi()
        api.onPhone = { _, _ -> throw notFound() }
        val vm = viewModel(api, PHONE_REQUEST_ID, PHONE_REQUEST_ID_2)
        vm.present(process(state = "WAITING_FOR_PHONE", requiredField = "PHONE_NUMBER", canSubmitPhone = true))
        runCurrent()
        vm.changePhone(PHONE)
        vm.submitPhone()
        runCurrent()

        // Un 404 no acredita que el proceso ni el envío no existan.
        assertEquals(PhoneStatus.UNCERTAIN, vm.state.value.phone)
        assertEquals(1, api.phoneSubmissions.size)
        vm.submitPhone()
        runCurrent()
        assertEquals(1, api.phoneSubmissions.size)
        assertFalse(vm.state.value.canSubmitPhone)

        api.onProcess = {
            process(state = "WAITING_FOR_PHONE", requiredField = "PHONE_NUMBER", canSubmitPhone = true)
        }
        vm.refresh()
        runCurrent()
        assertEquals(listOf(REQUEST_ID), api.processes)
        assertTrue(vm.state.value.canSubmitPhone)

        api.onPhone = { _, _ -> process(state = "PHONE_QUEUED", canSubmitPhone = false) }
        vm.changePhone(PHONE)
        vm.submitPhone()
        runCurrent()
        assertEquals(
            listOf(PHONE_REQUEST_ID, PHONE_REQUEST_ID_2),
            api.phoneSubmissions.map { it.second.requestId },
        )
    }

    @Test
    fun aRejectedPhoneWhoseReadFailsBlocksResendingUntilVerified() = runTest(dispatcher) {
        val api = FakeApi()
        api.onPhone = { _, _ ->
            throw rejected("El plazo para enviar el teléfono venció.", processId = REQUEST_ID)
        }
        api.onProcess = { throw uncertain(READ_MESSAGE) }
        val vm = viewModel(api, PHONE_REQUEST_ID, PHONE_REQUEST_ID_2)
        vm.present(process(state = "WAITING_FOR_PHONE", requiredField = "PHONE_NUMBER", canSubmitPhone = true))
        runCurrent()
        vm.changePhone(PHONE)
        vm.submitPhone()
        runCurrent()

        vm.refresh()
        runCurrent()

        // El rechazo no se confirma con el GET; el último estado ya puede estar vencido.
        assertEquals(listOf(REQUEST_ID), api.processes)
        assertEquals(PhoneStatus.UNCERTAIN, vm.state.value.phone)
        assertEquals(1, api.phoneSubmissions.size)
        vm.submitPhone()
        runCurrent()
        assertEquals(1, api.phoneSubmissions.size)
        assertFalse(vm.state.value.canSubmitPhone)

        api.onProcess = {
            process(state = "WAITING_FOR_PHONE", requiredField = "PHONE_NUMBER", canSubmitPhone = true)
        }
        api.onPhone = { _, _ -> process(state = "PHONE_QUEUED", canSubmitPhone = false) }
        vm.refresh()
        runCurrent()
        assertTrue(vm.state.value.canSubmitPhone)
        vm.changePhone(PHONE)
        vm.submitPhone()
        runCurrent()
        assertEquals(2, api.phoneSubmissions.size)
        assertEquals(PHONE_REQUEST_ID_2, api.phoneSubmissions.last().second.requestId)
    }

    @Test
    fun aLatePhoneResponseAfterResetDoesNotPublishState() = runTest(dispatcher) {
        val api = FakeApi()
        val response = CompletableDeferred<ReservationProcess>()
        api.onPhone = { _, _ -> response.await() }
        val vm = viewModel(api, PHONE_REQUEST_ID)
        vm.present(process(state = "WAITING_FOR_PHONE", requiredField = "PHONE_NUMBER", canSubmitPhone = true))
        runCurrent()
        vm.changePhone(PHONE)
        vm.submitPhone()
        runCurrent()

        vm.reset()
        response.complete(process(state = "PHONE_QUEUED"))
        runCurrent()
        assertEquals(ReservationUiState(), vm.state.value)
    }

    @Test
    fun aLateStartResponseAfterResetDoesNotPublishState() = runTest(dispatcher) {
        val api = FakeApi()
        val response = CompletableDeferred<ReservationProcess>()
        api.onStart = { response.await() }
        val vm = viewModel(api)

        vm.start(selection)
        runCurrent()
        vm.reset()
        response.complete(process())
        runCurrent()

        assertEquals(ReservationUiState(), vm.state.value)
    }

    @Test
    fun aLateRefreshResponseAfterResetDoesNotPublishState() = runTest(dispatcher) {
        val api = FakeApi()
        val vm = viewModel(api)
        vm.present(process())
        runCurrent()

        val response = CompletableDeferred<ReservationProcess>()
        api.onProcess = { response.await() }
        vm.refresh()
        runCurrent()
        assertTrue(vm.state.value.loading)

        vm.reset()
        response.complete(process(state = "HELD"))
        runCurrent()

        assertEquals(ReservationUiState(), vm.state.value)
    }

    @Test
    fun aResponseFromAPreviousOperationDoesNotReplaceTheNewerOne() = runTest(dispatcher) {
        val api = FakeApi()
        val first = CompletableDeferred<ReservationProcess>()
        api.onStart = { first.await() }
        val vm = viewModel(api)
        vm.start(selection)
        runCurrent()

        vm.reset()
        val second = CompletableDeferred<ReservationProcess>()
        api.onStart = { second.await() }
        vm.start(selection)
        runCurrent()

        first.complete(process(state = "CONFIRMED"))
        runCurrent()
        assertTrue(vm.state.value.loading)
        assertNull(vm.state.value.process)

        second.complete(process(state = "HELD"))
        runCurrent()
        assertEquals("HELD", vm.state.value.process?.state)
    }

    private fun rejected(message: String, processId: String? = null) =
        ReservationException(ReservationFailure.REJECTED, processId, message)

    private fun uncertain(message: String) =
        ReservationException(ReservationFailure.UNCERTAIN, message = message)

    private fun notFound() =
        ReservationException(ReservationFailure.NOT_FOUND, message = "No encontramos esta solicitud.")

    private class FakeApi : ReservationsApi {
        val starts = mutableListOf<StartReservation>()
        val processes = mutableListOf<String>()
        val phoneSubmissions = mutableListOf<Pair<String, SubmitPhone>>()

        var onStart: suspend (StartReservation) -> ReservationProcess = { sampleProcess(it.requestId) }
        var onProcess: suspend (String) -> ReservationProcess = { sampleProcess(it) }
        var onPhone: suspend (String, SubmitPhone) -> ReservationProcess = { id, _ -> sampleProcess(id) }

        override suspend fun start(request: StartReservation): ReservationProcess {
            starts += request
            return onStart(request)
        }

        override suspend fun process(processId: String): ReservationProcess {
            processes += processId
            return onProcess(processId)
        }

        override suspend fun reservations(
            page: Int,
            size: Int,
        ): OwnReservationsPage = error("not used")

        override suspend fun cancel(processId: String): ReservationProcess = error("not used")

        override suspend fun submitPhone(
            processId: String,
            request: SubmitPhone,
        ): ReservationProcess {
            phoneSubmissions += processId to request
            return onPhone(processId, request)
        }

        private companion object {
            fun sampleProcess(id: String) = ReservationProcess(
                id = id,
                professionalId = 201,
                date = "2026-11-09",
                startTime = "12:30:00",
                state = "HOLD_PENDING",
                expiresAt = "2026-11-09T15:30:00Z",
                reasonCode = null,
                requiredField = null,
                canSubmitPhone = false,
                professionalFirstName = "Ana",
                professionalLastName = "Torres",
            )
        }
    }

    private companion object {
        const val REQUEST_ID = "b7273764-9bc3-43fd-b42c-8a9ca65c5639"
        const val PHONE_REQUEST_ID = "11111111-1111-4111-8111-111111111111"
        const val PHONE_REQUEST_ID_2 = "22222222-2222-4222-8222-222222222222"
        const val PHONE = "+54 9 11 5555-1234"
        const val START_MESSAGE = "No pudimos confirmar si tu solicitud quedó registrada. Pudo haberse registrado."
        const val READ_MESSAGE = "No pudimos actualizar el estado de tu solicitud."
        const val PHONE_UNCERTAIN_MESSAGE =
            "No pudimos confirmar si recibimos tu teléfono. El envío pudo haberse registrado."
    }
}
