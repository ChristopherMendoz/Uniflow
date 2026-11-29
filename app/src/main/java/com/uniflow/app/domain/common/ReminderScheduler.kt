package com.uniflow.app.domain.common

import java.time.Instant

/** A qué se refiere un recordatorio: una tarea o un examen. */
data class ReminderTarget(val kind: Kind, val id: String) {
    enum class Kind { TASK, EXAM }
}

/**
 * Programa avisos locales en el sistema (#41). La implementación no garantiza la hora exacta:
 * Android puede retrasarlos para ahorrar batería (PROJECT_DEFINITION §7.9).
 */
interface ReminderScheduler {
    /** Programa o reemplaza el aviso de [target]. */
    fun schedule(target: ReminderTarget, at: Instant)
    fun cancel(target: ReminderTarget)
    fun cancelAll()
}
