package com.uniflow.app.domain.model

import java.time.DayOfWeek
import java.time.Instant

/**
 * Horario de un período académico real (DATABASE_SCHEMA §3.8, PRODUCT_SPEC §5.5). Hay uno por
 * período; se crea al añadir el primer bloque o al marcar su estado.
 */
data class Schedule(
    val id: String,
    val studentProgramId: String,
    val academicPeriodId: String,
    val status: ScheduleStatus,
    val createdAt: Instant,
    val updatedAt: Instant,
)

/** Provisional mientras se arma; confirmado cuando coincide con la inscripción. */
enum class ScheduleStatus { PROVISIONAL, CONFIRMED }

/**
 * Bloque semanal: una asignatura del programa ([subjectId]) o una actividad con nombre ([title]).
 * [startMinute] y [endMinute]: minutos desde las 00:00, con `start < end` dentro del mismo día.
 */
data class ScheduleBlock(
    val id: String,
    val scheduleId: String,
    val subjectId: String?,
    val title: String?,
    val dayOfWeek: DayOfWeek,
    val startMinute: Int,
    val endMinute: Int,
    val location: String?,
    val instructor: String?,
    val groupLabel: String?,
    val createdAt: Instant,
    val updatedAt: Instant,
)

/** Detección de solapamientos (pura). Bloques que solo se tocan (uno termina cuando empieza otro) no chocan. */
object ScheduleConflicts {

    const val MINUTES_PER_DAY = 24 * 60

    fun overlaps(day: DayOfWeek, start: Int, end: Int, other: ScheduleBlock): Boolean =
        day == other.dayOfWeek && start < other.endMinute && other.startMinute < end

    fun overlaps(a: ScheduleBlock, b: ScheduleBlock): Boolean = a.id != b.id && overlaps(a.dayOfWeek, a.startMinute, a.endMinute, b)

    /** Para cada bloque, los IDs de los bloques con los que se solapa (solo los que tienen alguno). */
    fun detect(blocks: List<ScheduleBlock>): Map<String, List<String>> {
        val result = mutableMapOf<String, MutableList<String>>()
        blocks.groupBy { it.dayOfWeek }.values.forEach { day ->
            val sorted = day.sortedWith(compareBy({ it.startMinute }, { it.endMinute }, { it.id }))
            sorted.forEachIndexed { i, a ->
                // Ordenados por inicio: en cuanto uno empieza después de que termina [a], los demás también.
                for (j in i + 1 until sorted.size) {
                    val b = sorted[j]
                    if (b.startMinute >= a.endMinute) break
                    result.getOrPut(a.id) { mutableListOf() } += b.id
                    result.getOrPut(b.id) { mutableListOf() } += a.id
                }
            }
        }
        return result
    }
}
