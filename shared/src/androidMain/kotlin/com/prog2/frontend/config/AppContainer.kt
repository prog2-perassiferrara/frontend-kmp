package com.prog2.frontend.config

import android.content.Context
import androidx.lifecycle.ProcessLifecycleOwner
import com.prog2.frontend.network.ApiConfiguration
import com.prog2.frontend.network.ApiHttpClient
import com.prog2.frontend.network.AuthenticatedApiClient
import com.prog2.frontend.availability.data.KtorAvailabilityApi
import com.prog2.frontend.catalog.data.KtorCatalogApi
import com.prog2.frontend.registration.data.KtorRegistrationApi
import com.prog2.frontend.reservation.data.KtorReservationsApi
import com.prog2.frontend.session.JwtExpiry
import com.prog2.frontend.session.SessionLifecycleObserver
import com.prog2.frontend.session.SessionManager
import com.prog2.frontend.session.data.AndroidEncryptedSessionStore
import com.prog2.frontend.session.data.KtorAuthApi
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.ConnectionPool
import java.util.concurrent.TimeUnit
import kotlin.time.Clock

/** Cableado Android por proceso; los consumidores reciben sus colaboradores por constructor. */
class AppContainer(context: Context, configuration: ApiConfiguration) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val client = ApiHttpClient().create(
        OkHttp.create {
            config {
                retryOnConnectionFailure(false)
                // El servidor cierra las conexiones sin uso a los 60 s: descartarlas antes evita usar una cerrada.
                connectionPool(ConnectionPool(5, 30, TimeUnit.SECONDS))
                followRedirects(false)
                followSslRedirects(false)
            }
        },
    )
    val sessions = SessionManager(
        KtorAuthApi(client, configuration),
        AndroidEncryptedSessionStore(context.applicationContext),
        JwtExpiry(),
        Clock.System,
    )
    val authenticatedApi = AuthenticatedApiClient(client, configuration, sessions)
    val registrationApi = KtorRegistrationApi(client, configuration)
    val catalogApi = KtorCatalogApi(authenticatedApi)
    val availabilityApi = KtorAvailabilityApi(authenticatedApi)
    val reservationsApi = KtorReservationsApi(authenticatedApi)

    init {
        scope.launch { sessions.restore() }
        ProcessLifecycleOwner.get().lifecycle.addObserver(SessionLifecycleObserver(sessions, scope))
    }
}
