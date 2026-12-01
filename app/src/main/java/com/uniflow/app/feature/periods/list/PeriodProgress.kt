package com.uniflow.app.feature.periods.list

import com.uniflow.app.domain.model.AcademicPeriod
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Avance de un período por días transcurridos (#133), para la tarjeta del período actual. */
object PeriodProgress {

    /**
     * Fracción de días transcurridos entre el inicio y el fin (ambos incluidos), de 0 a 1; `null`
     * si al período le falta una fecha o el fin es anterior al inicio.
     */
    fun fraction(period: AcademicPeriod, today: LocalDate): Float? {
        val start = period.startDate ?: return null
        val end = period.endDate ?: return null
        if (end < start) return null
        val total = ChronoUnit.DAYS.between(start, end) + 1
        val elapsed = (ChronoUnit.DAYS.between(start, today) + 1).coerceIn(0, total)
        return elapsed.toFloat() / total
    }
}
