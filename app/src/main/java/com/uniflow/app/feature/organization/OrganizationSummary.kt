package com.uniflow.app.feature.organization

import com.uniflow.app.domain.usecase.organization.ExamItem
import com.uniflow.app.domain.usecase.organization.OrganizationOverview
import java.time.temporal.ChronoUnit

/** Contadores de las fichas de resumen (#133). */
data class OrganizationCounts(val total: Int, val pending: Int, val done: Int, val overdue: Int)

/** El examen fechado más cercano, desde hoy, y cuántos días faltan (0 = hoy). */
data class NextExam(val item: ExamItem, val daysUntil: Long)

object OrganizationSummary {

    /** Tareas: pendientes son las que aún están a tiempo (con fecha futura o sin fecha). */
    fun taskCounts(overview: OrganizationOverview): OrganizationCounts {
        val pending = overview.upcomingTasks.size + overview.undatedTasks.size
        val overdue = overview.overdueTasks.size
        val done = overview.doneTasks.size
        return OrganizationCounts(total = pending + overdue + done, pending = pending, done = done, overdue = overdue)
    }

    /** Exámenes: los próximos (fechados o no) cuentan como pendientes y los pasados como hechos. */
    fun examCounts(overview: OrganizationOverview): OrganizationCounts {
        val pending = overview.upcomingExams.size + overview.undatedExams.size
        val done = overview.pastExams.size
        return OrganizationCounts(total = pending + done, pending = pending, done = done, overdue = 0)
    }

    fun nextExam(overview: OrganizationOverview): NextExam? {
        val item = overview.upcomingExams.firstOrNull { it.exam.date != null } ?: return null
        val date = item.exam.date ?: return null
        return NextExam(item, ChronoUnit.DAYS.between(overview.today, date))
    }
}
