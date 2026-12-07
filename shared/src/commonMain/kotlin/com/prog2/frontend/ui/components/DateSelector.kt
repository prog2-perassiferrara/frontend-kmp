package com.prog2.frontend.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.prog2.frontend.ui.components.DatePresentation.displayDate

/** Botón que abre el calendario de Material 3. Solo deja elegir desde hoy en adelante. */
internal class DateSelector {
    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun Content(
        date: String,
        onDate: (String) -> Unit,
        label: String = "Fecha",
        enabled: Boolean = true,
        onClear: (() -> Unit)? = null,
    ) {
        var open by remember { mutableStateOf(false) }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(onClick = { open = true }, enabled = enabled) {
                Text(if (date.isEmpty()) "$label: elegir" else "$label: ${displayDate(date)}")
            }
            if (onClear != null && date.isNotEmpty()) {
                TextButton(onClick = onClear, enabled = enabled) { Text("Quitar") }
            }
        }

        if (open) {
            val today = Dates.today()
            val picker = rememberDatePickerState(
                initialSelectedDateMillis = Dates.toPickerMillis(date),
                selectableDates = object : SelectableDates {
                    // Las fechas `AAAA-MM-DD` se ordenan igual como texto.
                    override fun isSelectableDate(utcTimeMillis: Long) = Dates.fromPickerMillis(utcTimeMillis) >= today
                },
            )
            DatePickerDialog(
                onDismissRequest = { open = false },
                confirmButton = {
                    TextButton(onClick = {
                        picker.selectedDateMillis?.let { onDate(Dates.fromPickerMillis(it)) }
                        open = false
                    }) { Text("Aceptar") }
                },
                dismissButton = { TextButton(onClick = { open = false }) { Text("Cancelar") } },
            ) {
                DatePicker(state = picker, showModeToggle = false)
            }
        }
    }
}
