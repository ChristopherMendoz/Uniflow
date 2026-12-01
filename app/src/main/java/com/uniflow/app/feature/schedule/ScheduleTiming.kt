package com.uniflow.app.feature.schedule

import com.uniflow.app.domain.usecase.schedule.ScheduleEntry
import java.time.LocalDateTime

/**
 * Bloques en curso y el siguiente según la hora [now] (#133). Solo tiene sentido en un período en
 * curso: el horario se repite cada semana.
 *
 * @property current IDs de los bloques que están ocurriendo ahora.
 * @property next el próximo bloque que empieza a partir de ahora, esta semana o la siguiente;
 * `null` si el horario está vacío.
 * @property daysUntilNext días hasta [next]: 0 hoy, 1 mañana…
 */
data class ScheduleMoment(val current: Set<String>, val next: ScheduleEntry?, val daysUntilNext: Int?)

object ScheduleTiming {

    fun moment(entries: List<ScheduleEntry>, now: LocalDateTime): ScheduleMoment {
        val today = now.dayOfWeek
        val minute = now.hour * 60 + now.minute
        val current = entries
            .filter { it.block.dayOfWeek == today && it.block.startMinute <= minute && minute < it.block.endMinute }
            .map { it.block.id }
            .toSet()
        // Días hasta cada bloque; uno de hoy que ya empezó cuenta para la semana que viene.
        val next = entries
            .map { entry ->
                val days = (entry.block.dayOfWeek.value - today.value).mod(7)
                val ahead = if (days == 0 && entry.block.startMinute <= minute) 7 else days
                entry to ahead
            }
            .minWithOrNull(compareBy({ it.second }, { it.first.block.startMinute }))
        return ScheduleMoment(current, next?.first, next?.second)
    }
}
