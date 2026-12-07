package com.prog2.frontend.session

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import com.prog2.frontend.session.data.AuthApi
import com.prog2.frontend.session.data.SessionStore
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * Guarda la sesión del proceso: el token, cuándo vence y el estado que ven las
 * pantallas. Todo corre en el hilo principal, como los ViewModels.
 */
class SessionManager(
    private val authApi: AuthApi,
    private val store: SessionStore,
    private val expiry: JwtExpiry,
    private val clock: Clock,
) {
    private val mutableState = mutableStateOf(SessionState())
    private var restored = false
    private var token: String? = null
    private var expiresAt: Instant? = null

    val state: State<SessionState> = mutableState

    /** Al abrir la app, recupera el token guardado si sigue vigente. */
    suspend fun restore() {
        if (restored) return
        restored = true
        try {
            val saved = store.read()
            if (saved == null) {
                mutableState.value = SessionState(SessionStatus.SIGNED_OUT)
                return
            }
            val savedExpiry = expiry.read(saved)
            if (clock.now() < savedExpiry) {
                token = saved
                expiresAt = savedExpiry
                mutableState.value = SessionState(SessionStatus.SIGNED_IN)
                return
            }
        } catch (_: SessionException) {
            // Un token ilegible se trata igual que uno vencido.
        }
        clear(SessionError.SESSION_REQUIRED)
    }

    /**
     * Autentica, guarda el token y publica la sesión.
     *
     * @throws SessionException con el fallo presentable correspondiente.
     */
    suspend fun signIn(username: String, password: String, rememberMe: Boolean) {
        restore()
        val raw = authApi.authenticate(username, password, rememberMe)
        val receivedExpiry = expiry.read(raw)
        store.save(raw)
        token = raw
        expiresAt = receivedExpiry
        mutableState.value = SessionState(SessionStatus.SIGNED_IN)
    }

    /** Cierre local: borra el token guardado. */
    suspend fun signOut() {
        restore()
        clear(null)
    }

    /** Token para un pedido. Si ya venció, cierra la sesión y no lo envía. */
    internal suspend fun token(): String {
        restore()
        val current = token
        val currentExpiry = expiresAt
        if (current == null || currentExpiry == null || clock.now() >= currentExpiry) {
            if (current != null) clear(SessionError.SESSION_REQUIRED)
            throw SessionException(SessionError.SESSION_REQUIRED)
        }
        return current
    }

    /** El backend respondió 401: el token dejó de servir. */
    internal suspend fun expire() = clear(SessionError.SESSION_REQUIRED)

    private suspend fun clear(reason: SessionError?) {
        token = null
        expiresAt = null
        val error = try {
            store.clear()
            reason
        } catch (failure: SessionException) {
            failure.error
        }
        mutableState.value = SessionState(SessionStatus.SIGNED_OUT, error)
    }
}
