package com.prog2.frontend.ui.reservation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.prog2.frontend.ui.components.DatePresentation.displayDate
import com.prog2.frontend.ui.components.DatePresentation.displayTime
import com.prog2.frontend.ui.reservation.ProcessPresentation.processStatusLabel
import com.prog2.frontend.ui.reservation.ProcessPresentation.processReason
import com.prog2.frontend.ui.reservation.ProcessPresentation.expirationNotice

/**
 * Presenta el proceso informado por Turnos: envío en curso, fase, vencimiento,
 * incertidumbre y rechazo. El teléfono solo se envía si Turnos lo habilita y el
 * resultado se muestra sin declarar una confirmación prematura.
 */
class ProcessScreen {
    @Composable
    fun Content(
        viewModel: ReservationViewModel,
        onBack: () -> Unit,
    ) {
        val state = viewModel.state.value
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Reserva", style = MaterialTheme.typography.headlineSmall)
            TextButton(onClick = onBack) { Text("Volver") }
        }
        val process = state.process ?: return
        process.professionalName.takeIf { it.isNotBlank() }?.let {
            Text(it, style = MaterialTheme.typography.titleMedium)
        }
        Text("${displayDate(process.date)} · ${displayTime(process.startTime)}", style = MaterialTheme.typography.bodyMedium)
        HorizontalDivider()

        val status = when (state.phone) {
            PhoneStatus.SENDING -> "Enviando teléfono…"
            PhoneStatus.UNCERTAIN -> "Actualizá el estado antes de volver a enviar el teléfono."
            PhoneStatus.IDLE -> processStatusLabel(process)
        }
        Text(status, style = MaterialTheme.typography.titleMedium)
        processReason(process.reasonCode)?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        expirationNotice(process)?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        if (state.phone == PhoneStatus.IDLE && process.canSubmitPhone) {
            PhoneForm(state, viewModel::changePhone, viewModel::submitPhone)
        }
        if (state.phone != PhoneStatus.IDLE) state.phoneMessage?.let { Message(it) }
        state.message?.let { Message(it) }
        if (state.loading) CircularProgressIndicator()

        if (!process.isFinal) {
            Button(onClick = viewModel::refresh, enabled = !state.loading, modifier = Modifier.fillMaxWidth()) {
                Text(if (state.loading && state.phone != PhoneStatus.SENDING) "Actualizando…" else "Actualizar estado")
            }
        }
    }

    @Composable
    private fun PhoneForm(
        state: ReservationUiState,
        onPhoneChange: (String) -> Unit,
        onSubmitPhone: () -> Unit,
    ) {
        OutlinedTextField(
            value = state.phoneNumber,
            onValueChange = onPhoneChange,
            label = { Text("Teléfono") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = !state.loading,
            isError = state.phoneMessage != null,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Phone,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(
                onDone = { if (state.canSubmitPhone) onSubmitPhone() },
            ),
        )
        Button(
            onClick = onSubmitPhone,
            enabled = state.canSubmitPhone,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Enviar teléfono")
        }
        state.phoneMessage?.let { Message(it) }
    }

    @Composable
    private fun Message(message: String) {
        Text(
            message,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

