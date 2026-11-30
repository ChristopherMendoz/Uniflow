package com.uniflow.app.domain.usecase.organization

import com.uniflow.app.domain.common.ReminderScheduler
import com.uniflow.app.domain.common.ReminderTarget
import com.uniflow.app.domain.model.Exam
import com.uniflow.app.domain.model.ReminderRule
import com.uniflow.app.domain.model.Task
import com.uniflow.app.domain.repository.OrganizationRepository
import com.uniflow.app.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import javax.inject.Inject

/*
 * Recordatorios de tareas y exámenes (#41). Decisiones del usuario: WorkManager, un recordatorio por
 * elemento y, sin hora, las 8:00 del día. Los avisos ya pasados no se programan.
 */

/**
 * Mantiene los avisos del sistema al día con la base. Un fallo al programar no impide guardar la
 * tarea o el examen: se devuelve `false` y el arranque de la app vuelve a sincronizar todo.
 */
class ReminderSync @Inject constructor(
    private val scheduler: ReminderScheduler,
    private val repository: OrganizationRepository,
    private val preferences: UserPreferencesRepository,
    private val clock: Clock,
    private val zone: ZoneId,
) {
    private suspend fun enabled() = preferences.preferences.first().remindersEnabled

    private fun now(): LocalDateTime = LocalDateTime.ofInstant(clock.instant(), zone)

    /** Programa el aviso si corresponde; si no, lo cancela. */
    suspend fun syncTask(task: Task): Boolean = guarded {
        val target = ReminderTarget(ReminderTarget.Kind.TASK, task.id)
        apply(target, ReminderRule.triggerAt(task).takeIf { !task.isDone })
    }

    suspend fun syncExam(exam: Exam): Boolean = guarded {
        apply(ReminderTarget(ReminderTarget.Kind.EXAM, exam.id), ReminderRule.triggerAt(exam))
    }

    fun cancel(target: ReminderTarget): Boolean = try {
        scheduler.cancel(target)
        true
    } catch (e: IllegalStateException) {
        false
    }

    /** Rehace todos los avisos: al arrancar (p. ej. tras restaurar un respaldo) y al cambiar el ajuste. */
    suspend fun syncAll(): Boolean = guarded {
        scheduler.cancelAll()
        if (enabled()) {
            val now = now()
            repository.getTasksWithReminder().forEach { task -> schedule(ReminderTarget(ReminderTarget.Kind.TASK, task.id), ReminderRule.triggerAt(task), now) }
            repository.getExamsWithReminder().forEach { exam -> schedule(ReminderTarget(ReminderTarget.Kind.EXAM, exam.id), ReminderRule.triggerAt(exam), now) }
        }
    }

    private suspend fun apply(target: ReminderTarget, trigger: LocalDateTime?) {
        if (trigger == null || !enabled() || !trigger.isAfter(now())) scheduler.cancel(target) else schedule(target, trigger, now())
    }

    private fun schedule(target: ReminderTarget, trigger: LocalDateTime?, now: LocalDateTime) {
        if (trigger != null && trigger.isAfter(now)) scheduler.schedule(target, trigger.atZone(zone).toInstant())
    }

    /** El planificador del sistema puede fallar (p. ej. sin inicializar): no se oculta, se informa con `false`. */
    private suspend fun guarded(block: suspend () -> Unit): Boolean = try {
        block()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: IllegalStateException) {
        false
    }
}

/** Lo que muestra la notificación. */
data class ReminderNotice(val kind: ReminderTarget.Kind, val title: String, val date: LocalDate, val minute: Int?)

/**
 * Qué avisar cuando el sistema ejecuta un recordatorio. `null` si ya no corresponde: el ajuste está
 * apagado, el elemento se borró o completó, o perdió su fecha o su recordatorio.
 */
class GetReminderNoticeUseCase @Inject constructor(
    private val repository: OrganizationRepository,
    private val preferences: UserPreferencesRepository,
) {
    suspend operator fun invoke(target: ReminderTarget): ReminderNotice? {
        if (!preferences.preferences.first().remindersEnabled) return null
        return when (target.kind) {
            ReminderTarget.Kind.TASK -> repository.getTask(target.id)
                ?.takeIf { !it.isDone && it.reminder != null }
                ?.let { task -> task.dueDate?.let { ReminderNotice(target.kind, task.title, it, task.dueMinute) } }
            ReminderTarget.Kind.EXAM -> repository.getExam(target.id)
                ?.takeIf { it.reminder != null }
                ?.let { exam -> exam.date?.let { ReminderNotice(target.kind, exam.title, it, exam.startMinute) } }
        }
    }
}

/** Activa o desactiva todos los recordatorios y rehace los avisos. */
class SetRemindersEnabledUseCase @Inject constructor(
    private val preferences: UserPreferencesRepository,
    private val sync: ReminderSync,
) {
    suspend operator fun invoke(enabled: Boolean): Boolean {
        preferences.setRemindersEnabled(enabled)
        return sync.syncAll()
    }
}

/** Si los recordatorios están activados en Ajustes. */
class ObserveRemindersEnabledUseCase @Inject constructor(
    private val preferences: UserPreferencesRepository,
) {
    operator fun invoke(): Flow<Boolean> = preferences.preferences.map { it.remindersEnabled }
}
