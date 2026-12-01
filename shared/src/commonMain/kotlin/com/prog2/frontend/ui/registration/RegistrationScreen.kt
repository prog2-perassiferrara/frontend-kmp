package com.prog2.frontend.ui.registration

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.prog2.frontend.ui.components.FieldError
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

/** Presenta el formulario de alta; toda validación y operación pertenece al ViewModel. */
class RegistrationScreen {
    private val fieldError = FieldError()

    @Composable
    fun Content(
        viewModel: RegistrationViewModel,
        onBackToLogin: () -> Unit,
    ) {
        val state = viewModel.state.value
        val enabled = !state.isSubmitting && !state.accountCreated
        Text("Crear cuenta", style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(
            value = state.login,
            onValueChange = viewModel::changeLogin,
            label = { Text("Usuario") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = enabled,
            isError = state.loginError != null,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Next),
        )
        state.loginError?.let { fieldError.Content(it) }
        OutlinedTextField(
            value = state.email,
            onValueChange = viewModel::changeEmail,
            label = { Text("Correo") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = enabled,
            isError = state.emailError != null,
            keyboardOptions = KeyboardOptions(
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Next,
            ),
        )
        state.emailError?.let { fieldError.Content(it) }
        OutlinedTextField(
            value = state.firstName,
            onValueChange = viewModel::changeFirstName,
            label = { Text("Nombre") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = enabled,
            isError = state.firstNameError != null,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Next),
        )
        state.firstNameError?.let { fieldError.Content(it) }
        OutlinedTextField(
            value = state.lastName,
            onValueChange = viewModel::changeLastName,
            label = { Text("Apellido") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = enabled,
            isError = state.lastNameError != null,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Next),
        )
        state.lastNameError?.let { fieldError.Content(it) }
        OutlinedTextField(
            value = state.password,
            onValueChange = viewModel::changePassword,
            label = { Text("Contraseña") },
            modifier = Modifier.fillMaxWidth(),
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            enabled = enabled,
            isError = state.passwordError != null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (enabled) viewModel.submit() }),
        )
        state.passwordError?.let { fieldError.Content(it) }
        state.formError?.let { fieldError.Content(it) }
        if (state.accountCreated) {
            Text(
                "Cuenta creada. No pudimos iniciar sesión automáticamente; volvé a ingresar con tus credenciales.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (!state.accountCreated) {
            Button(onClick = viewModel::submit, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                Text(if (state.isSubmitting) "Creando cuenta…" else "Crear cuenta")
            }
            if (state.isSubmitting) CircularProgressIndicator()
        }
        TextButton(
            onClick = onBackToLogin,
            enabled = !state.isSubmitting,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (state.accountCreated) "Ir a iniciar sesión" else "Ya tengo cuenta")
        }
    }
}
