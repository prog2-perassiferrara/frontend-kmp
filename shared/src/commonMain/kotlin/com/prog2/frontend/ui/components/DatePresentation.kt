package com.prog2.frontend.ui.components

/** Formatos de fecha y hora comunes a las pantallas. */
internal object DatePresentation {
    /** Presenta una fecha ISO como DD/MM/AAAA. */
    fun displayDate(value: String): String {
        val parts = value.split("-")
        if (parts.size != 3 || parts[0].length != 4 || parts[1].length != 2 || parts[2].length != 2) {
            return value
        }
        return "${parts[2]}/${parts[1]}/${parts[0]}"
    }

    /** El contrato acepta `HH:mm` y `HH:mm:ss`; la pantalla muestra la hora local de atención. */
    fun displayTime(value: String): String = value.take(5)
}
