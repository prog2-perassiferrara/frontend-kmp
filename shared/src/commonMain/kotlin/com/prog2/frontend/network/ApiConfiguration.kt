package com.prog2.frontend.network

import io.ktor.http.Url

/** URLs de los dos backends, tomadas de la configuración del build. */
class ApiConfiguration(turnosBaseUrl: String, catalogBaseUrl: String) {
    private val turnos = Url(turnosBaseUrl)
    private val catalog = Url(catalogBaseUrl)

    internal fun baseUrl(backend: Backend): Url = when (backend) {
        Backend.TURNOS -> turnos
        Backend.CATALOG -> catalog
    }
}

enum class Backend { TURNOS, CATALOG }
