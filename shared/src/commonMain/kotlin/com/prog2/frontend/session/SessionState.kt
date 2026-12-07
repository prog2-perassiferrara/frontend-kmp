package com.prog2.frontend.session

/** Estado público de la sesión; nunca contiene el bearer ni la contraseña. */
data class SessionState(
    val status: SessionStatus = SessionStatus.RESTORING,
    val error: SessionError? = null,
)

enum class SessionStatus { RESTORING, SIGNED_OUT, SIGNED_IN }
