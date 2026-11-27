package com.uniflow.app.domain.model

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime

/*
 * Organización personal (DATABASE_SCHEMA §3.9, PRODUCT_SPEC §5.6): tareas, entregas y exámenes de
 * un programa. Fecha y hora son opcionales y locales (sin zona): «el viernes a las 23:59».
 */

data class Task(
    val id: String,
    val studentProgramId: String,
    /** Asignatura relacionada, opcional. */
    val subjectId: String?,
    val title: String,
    val description: String?,
    val dueDate: LocalDate?,
    /** Minutos desde las 00:00; solo si hay [dueDate]. */
    val dueMinute: Int?,
    val priority: TaskPriority,
    val status: TaskStatus,
    val completedAt: Instant?,
    val createdAt: Instant,
    val updatedAt: Instant,
) {
    val isDone: Boolean get() = status == TaskStatus.DONE

    /** Pendiente y con la fecha (y hora, si la tiene) ya pasada. Sin hora, vence al terminar el día. */
    fun isOverdue(now: LocalDateTime): Boolean {
        if (isDone || dueDate == null) return false
        val today = now.toLocalDate()
        return dueDate < today || (dueDate == today && dueMinute != null && dueMinute < now.hour * 60 + now.minute)
    }
}

enum class TaskPriority { LOW, MEDIUM, HIGH }

enum class TaskStatus { PENDING, DONE }

data class Exam(
    val id: String,
    val studentProgramId: String,
    val subjectId: String?,
    val title: String,
    val date: LocalDate?,
    /** Hora de inicio en minutos desde las 00:00; solo si hay [date]. */
    val startMinute: Int?,
    val location: String?,
    val notes: String?,
    val createdAt: Instant,
    val updatedAt: Instant,
) {
    /** Ya pasó: su día es anterior a hoy. Un examen de hoy sigue siendo próximo todo el día. */
    fun isPast(today: LocalDate): Boolean = date != null && date < today
}
