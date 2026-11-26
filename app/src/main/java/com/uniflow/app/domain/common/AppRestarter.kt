package com.uniflow.app.domain.common

/** Reinicia la app para aplicar una restauración antes de abrir la base. */
fun interface AppRestarter {
    fun restart()
}
