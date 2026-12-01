package com.uniflow.app.feature.organization

import com.uniflow.app.domain.model.Exam
import com.uniflow.app.domain.model.Task
import com.uniflow.app.domain.model.TaskPriority
import com.uniflow.app.domain.model.TaskStatus
import com.uniflow.app.domain.usecase.organization.ExamItem
import com.uniflow.app.domain.usecase.organization.OrganizationOverview
import com.uniflow.app.domain.usecase.organization.TaskItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/** Fichas de resumen y cuenta atrás del próximo examen (#133). */
class OrganizationSummaryTest {

    private val today = LocalDate.of(2026, 11, 30)

    private fun task(id: String, status: TaskStatus = TaskStatus.PENDING, overdue: Boolean = false) = TaskItem(
        Task(id, "p", null, id, null, null, null, TaskPriority.MEDIUM, status, null, Instant.EPOCH, Instant.EPOCH),
        subjectName = null,
        overdue = overdue,
    )

    private fun exam(id: String, date: LocalDate?) =
        ExamItem(Exam(id, "p", null, id, date, null, null, null, Instant.EPOCH, Instant.EPOCH), subjectName = null)

    private fun overview(
        overdue: List<TaskItem> = emptyList(),
        upcoming: List<TaskItem> = emptyList(),
        undated: List<TaskItem> = emptyList(),
        done: List<TaskItem> = emptyList(),
        upcomingExams: List<ExamItem> = emptyList(),
        undatedExams: List<ExamItem> = emptyList(),
        pastExams: List<ExamItem> = emptyList(),
    ) = OrganizationOverview("p", today, overdue, upcoming, undated, done, upcomingExams, undatedExams, pastExams)

    @Test
    fun cuentaLasTareasPorEstado() {
        val counts = OrganizationSummary.taskCounts(
            overview(
                overdue = listOf(task("v", overdue = true)),
                upcoming = listOf(task("a"), task("b")),
                undated = listOf(task("c")),
                done = listOf(task("d", TaskStatus.DONE)),
            ),
        )
        assertEquals(OrganizationCounts(total = 5, pending = 3, done = 1, overdue = 1), counts)
    }

    @Test
    fun cuentaLosExamenes() {
        val counts = OrganizationSummary.examCounts(
            overview(upcomingExams = listOf(exam("a", today)), undatedExams = listOf(exam("b", null)), pastExams = listOf(exam("c", today.minusDays(3)))),
        )
        assertEquals(OrganizationCounts(total = 3, pending = 2, done = 1, overdue = 0), counts)
    }

    @Test
    fun proximoExamen_conLosDiasQueFaltan() {
        val next = OrganizationSummary.nextExam(overview(upcomingExams = listOf(exam("a", today.plusDays(4)), exam("b", today.plusDays(9)))))
        assertEquals("a", next?.item?.exam?.id)
        assertEquals(4L, next?.daysUntil)
    }

    @Test
    fun examenDeHoy_faltanCeroDias() {
        assertEquals(0L, OrganizationSummary.nextExam(overview(upcomingExams = listOf(exam("a", today))))?.daysUntil)
    }

    @Test
    fun sinExamenesFechados_noHayCuentaAtras() {
        assertNull(OrganizationSummary.nextExam(overview(undatedExams = listOf(exam("b", null)))))
    }
}
