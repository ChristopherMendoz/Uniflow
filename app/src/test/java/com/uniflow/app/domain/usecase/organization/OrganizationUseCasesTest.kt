package com.uniflow.app.domain.usecase.organization

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.domain.model.Exam
import com.uniflow.app.domain.model.Task
import com.uniflow.app.domain.model.TaskPriority
import com.uniflow.app.domain.model.TaskStatus
import com.uniflow.app.testing.CurriculumTestEnvironment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime

/** Tareas y exámenes (#39, #40) con Room real. Hoy en el entorno: 2026-11-24, 12:00. */
@RunWith(AndroidJUnit4::class)
class OrganizationUseCasesTest {

    private lateinit var env: CurriculumTestEnvironment
    private lateinit var calculo: String
    private val today = LocalDate.of(2026, 11, 24)

    @Before
    fun setUp() = runTest {
        env = CurriculumTestEnvironment()
        env.createProfileAndProgram("prog")
        env.createProfileAndProgram("otro", "Otro programa")
        env.selectProgram("prog")
        val version = env.adoptEmptyCurriculum("prog")
        calculo = env.curricula.getPlacedSubject(env.subject(version, env.period(version, "S1"), "Cálculo"))!!.subject.id
    }

    @After
    fun tearDown() = env.close()

    private suspend fun <T> Flow<T>.await(predicate: (T) -> Boolean): T =
        withContext(Dispatchers.Default) { withTimeout(5_000) { first(predicate) } }

    private suspend fun task(title: String, date: LocalDate? = null, minute: Int? = null, program: String = "prog", subject: String? = null): String =
        (env.saveTask(program, null, TaskInput(title, subjectId = subject, dueDate = date, dueMinute = minute)) as OrganizationResult.Success).value

    private suspend fun overview(predicate: (OrganizationOverview) -> Boolean = { true }): OrganizationOverview =
        (env.observeOrganization().await { it is OrganizationState.Ready && predicate(it.overview) } as OrganizationState.Ready).overview

    @Test
    fun tareas_seAgrupanPorVencimiento() = runTest {
        task("Ayer", today.minusDays(1))
        task("Hoy a las 8", today, 8 * 60)
        task("Hoy sin hora", today)
        task("Hoy a las 23:59", today, 23 * 60 + 59)
        task("Mañana", today.plusDays(1))
        task("Algún día")
        val hecha = task("Hecha", today.minusDays(3))
        assertEquals(OrganizationResult.Success(Unit), env.setTaskDone("prog", hecha, true))

        val o = overview { it.doneTasks.isNotEmpty() }
        assertEquals(listOf("Ayer", "Hoy a las 8"), o.overdueTasks.map { it.task.title })
        assertEquals(listOf("Hoy sin hora", "Hoy a las 23:59", "Mañana"), o.upcomingTasks.map { it.task.title })
        assertEquals(listOf("Algún día"), o.undatedTasks.map { it.task.title })
        assertEquals(listOf("Hecha"), o.doneTasks.map { it.task.title })
        assertFalse("Una completada no vence", o.doneTasks.single().overdue)
        assertEquals(today, o.today)
    }

    @Test
    fun completarYReabrir_guardaLaFecha() = runTest {
        val id = task("Informe")
        env.setTaskDone("prog", id, true)
        val done = env.organization.getTask(id)!!
        assertEquals(TaskStatus.DONE, done.status)
        assertEquals(env.now, done.completedAt)
        env.setTaskDone("prog", id, false)
        val pending = env.organization.getTask(id)!!
        assertEquals(TaskStatus.PENDING, pending.status)
        assertNull(pending.completedAt)
    }

    @Test
    fun validaciones() = runTest {
        assertEquals(OrganizationResult.Invalid(setOf(OrganizationError.TITLE_REQUIRED)), env.saveTask("prog", null, TaskInput("  ")))
        assertEquals(OrganizationResult.Invalid(setOf(OrganizationError.TIME_WITHOUT_DATE)), env.saveTask("prog", null, TaskInput("X", dueMinute = 60)))
        assertEquals(OrganizationResult.Invalid(setOf(OrganizationError.INVALID_TIME)), env.saveExam("prog", null, ExamInput("X", date = today, startMinute = 24 * 60)))
        assertEquals(OrganizationResult.Invalid(setOf(OrganizationError.SUBJECT_NOT_IN_PLAN)), env.saveExam("prog", null, ExamInput("X", subjectId = "no-existe")))
    }

    @Test
    fun programasDistintos_noSeMezclan() = runTest {
        val ajena = task("Ajena", program = "otro")
        task("Propia")
        val o = overview { it.undatedTasks.isNotEmpty() }
        assertEquals(listOf("Propia"), o.undatedTasks.map { it.task.title })
        assertEquals(OrganizationResult.NotFound, env.setTaskDone("prog", ajena, true))
        assertEquals(OrganizationResult.NotFound, env.deleteTask("prog", ajena))
        assertEquals(OrganizationResult.NotFound, env.saveTask("prog", ajena, TaskInput("Cambio")))
        assertNull(env.getTask("prog", ajena))
        assertEquals("Ajena", env.organization.getTask(ajena)?.title)
    }

    @Test
    fun editar_conservaEstadoYCreacion_yMuestraLaAsignatura() = runTest {
        val id = task("Informe", subject = calculo)
        env.setTaskDone("prog", id, true)
        val created = env.organization.getTask(id)!!
        assertTrue(env.saveTask("prog", id, TaskInput(" Informe final ", "Con anexos", calculo, today, null, TaskPriority.HIGH)) is OrganizationResult.Success)
        val updated = env.organization.getTask(id)!!
        assertEquals("Informe final", updated.title)
        assertEquals("Con anexos", updated.description)
        assertEquals(TaskPriority.HIGH, updated.priority)
        assertEquals(TaskStatus.DONE, updated.status)
        assertEquals(created.createdAt, updated.createdAt)
        assertEquals("Cálculo", overview { it.doneTasks.isNotEmpty() }.doneTasks.single().subjectName)
    }

    @Test
    fun examenes_proximosSinFechaYPasados_yEliminar() = runTest {
        env.saveExam("prog", null, ExamInput("Viejo", date = today.minusDays(10)))
        env.saveExam("prog", null, ExamInput("Reciente", date = today.minusDays(1)))
        val hoy = (env.saveExam("prog", null, ExamInput("Hoy", calculo, today, 7 * 60, " Aula 2 ")) as OrganizationResult.Success).value
        env.saveExam("prog", null, ExamInput("Por confirmar"))

        val o = overview { it.hasExams && it.undatedExams.isNotEmpty() }
        assertEquals("Un examen de hoy sigue próximo", listOf("Hoy"), o.upcomingExams.map { it.exam.title })
        assertEquals(listOf("Por confirmar"), o.undatedExams.map { it.exam.title })
        assertEquals("Los más recientes primero", listOf("Reciente", "Viejo"), o.pastExams.map { it.exam.title })
        assertEquals("Aula 2", env.getExam("prog", hoy)?.location)

        assertEquals(OrganizationResult.Success(Unit), env.deleteExam("prog", hoy))
        assertNull(env.organization.getExam(hoy))
    }

    @Test
    fun asignaturasDelPlan_paraRelacionar() = runTest {
        assertEquals(listOf("Cálculo"), env.getOrganizationSubjects("prog").map { it.name })
        assertTrue("Otro programa no es el actual", env.getOrganizationSubjects("otro").isEmpty())
    }

    @Test
    fun vencimiento_esPuro() {
        val base = Task("t", "p", null, "X", null, today, null, TaskPriority.MEDIUM, TaskStatus.PENDING, null, Instant.EPOCH, Instant.EPOCH)
        val noon = LocalDateTime.of(today, java.time.LocalTime.NOON)
        assertFalse("Sin hora vence al terminar el día", base.isOverdue(noon))
        assertTrue(base.copy(dueMinute = 11 * 60).isOverdue(noon))
        assertFalse(base.copy(dueMinute = 12 * 60).isOverdue(noon))
        assertTrue(base.copy(dueDate = today.minusDays(1)).isOverdue(noon))
        assertFalse(base.copy(dueDate = null).isOverdue(noon))
        val exam = Exam("e", "p", null, "X", today, null, null, null, Instant.EPOCH, Instant.EPOCH)
        assertFalse(exam.isPast(today))
        assertTrue(exam.isPast(today.plusDays(1)))
    }
}
