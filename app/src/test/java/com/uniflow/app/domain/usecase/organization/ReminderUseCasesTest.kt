package com.uniflow.app.domain.usecase.organization

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.domain.common.ReminderTarget
import com.uniflow.app.domain.model.ReminderOffset
import com.uniflow.app.domain.model.ReminderRule
import com.uniflow.app.testing.CurriculumTestEnvironment
import kotlinx.coroutines.test.runTest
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

/** Recordatorios (#41). Hoy en el entorno: 2026-11-24, 12:00 UTC. */
@RunWith(AndroidJUnit4::class)
class ReminderUseCasesTest {

    private lateinit var env: CurriculumTestEnvironment
    private val today = LocalDate.of(2026, 11, 24)

    @Before
    fun setUp() = runTest {
        env = CurriculumTestEnvironment()
        env.createProfileAndProgram("prog")
        env.selectProgram("prog")
    }

    @After
    fun tearDown() = env.close()

    private fun task(id: String) = ReminderTarget(ReminderTarget.Kind.TASK, id)
    private fun exam(id: String) = ReminderTarget(ReminderTarget.Kind.EXAM, id)
    private fun utc(date: LocalDate, hour: Int, minute: Int = 0): Instant = date.atTime(hour, minute).toInstant(java.time.ZoneOffset.UTC)

    private suspend fun saveTask(input: TaskInput, id: String? = null) = (env.saveTask("prog", id, input) as OrganizationResult.Success).value

    @Test
    fun regla_sinHoraSonLas8_yRestaLaAntelacion() {
        val day = LocalDate.of(2026, 12, 1)
        assertEquals(LocalDateTime.of(2026, 12, 1, 8, 0), ReminderRule.triggerAt(day, null, ReminderOffset.AT_TIME))
        assertEquals(LocalDateTime.of(2026, 11, 30, 8, 0), ReminderRule.triggerAt(day, null, ReminderOffset.DAY_BEFORE))
        assertEquals(LocalDateTime.of(2026, 12, 1, 22, 59), ReminderRule.triggerAt(day, 23 * 60 + 59, ReminderOffset.HOUR_BEFORE))
        assertEquals(LocalDateTime.of(2026, 11, 24, 7, 30), ReminderRule.triggerAt(day, 7 * 60 + 30, ReminderOffset.WEEK_BEFORE))
        ReminderOffset.entries.forEach { assertEquals(it, ReminderOffset.fromMinutes(it.minutesBefore)) }
        assertNull(ReminderOffset.fromMinutes(5))
    }

    @Test
    fun guardar_programa_yCambiarloReemplaza() = runTest {
        val id = saveTask(TaskInput("Informe", dueDate = today.plusDays(2), reminder = ReminderOffset.DAY_BEFORE))
        assertEquals(utc(today.plusDays(1), 8), env.reminderScheduler.scheduled[task(id)])
        assertEquals(ReminderOffset.DAY_BEFORE, env.organization.getTask(id)?.reminder)

        saveTask(TaskInput("Informe", dueDate = today.plusDays(2), dueMinute = 18 * 60, reminder = ReminderOffset.HOUR_BEFORE), id)
        assertEquals(utc(today.plusDays(2), 17), env.reminderScheduler.scheduled[task(id)])

        saveTask(TaskInput("Informe", dueDate = today.plusDays(2)), id)
        assertFalse("Sin recordatorio se cancela", task(id) in env.reminderScheduler.scheduled)
    }

    @Test
    fun avisoYaPasado_noSeProgramaPeroSeGuarda() = runTest {
        // Hoy a las 8:00 (sin hora, «a la hora»), pero ya son las 12:00.
        val id = saveTask(TaskInput("Hoy", dueDate = today, reminder = ReminderOffset.AT_TIME))
        assertTrue(env.reminderScheduler.scheduled.isEmpty())
        assertEquals(ReminderOffset.AT_TIME, env.organization.getTask(id)?.reminder)
    }

    @Test
    fun completarCancela_reabrirReprograma_yBorrarCancela() = runTest {
        val id = saveTask(TaskInput("Informe", dueDate = today.plusDays(3), reminder = ReminderOffset.AT_TIME))
        env.setTaskDone("prog", id, true)
        assertFalse(task(id) in env.reminderScheduler.scheduled)
        env.setTaskDone("prog", id, false)
        assertTrue(task(id) in env.reminderScheduler.scheduled)
        env.deleteTask("prog", id)
        assertFalse(task(id) in env.reminderScheduler.scheduled)
    }

    @Test
    fun examenes_programanYBorrarCancela() = runTest {
        val id = (env.saveExam("prog", null, ExamInput("Parcial", date = today.plusDays(7), startMinute = 9 * 60, reminder = ReminderOffset.WEEK_BEFORE)) as OrganizationResult.Success).value
        assertNull("Hace una semana sería hoy a las 9:00, que ya pasó", env.reminderScheduler.scheduled[exam(id)])
        env.saveExam("prog", id, ExamInput("Parcial", date = today.plusDays(7), startMinute = 9 * 60, reminder = ReminderOffset.DAY_BEFORE))
        assertEquals(utc(today.plusDays(6), 9), env.reminderScheduler.scheduled[exam(id)])
        env.deleteExam("prog", id)
        assertTrue(env.reminderScheduler.scheduled.isEmpty())
    }

    @Test
    fun recordatorioSinFecha_esInvalido() = runTest {
        assertEquals(
            OrganizationResult.Invalid(setOf(OrganizationError.REMINDER_WITHOUT_DATE)),
            env.saveTask("prog", null, TaskInput("X", reminder = ReminderOffset.AT_TIME)),
        )
    }

    @Test
    fun desactivar_cancelaTodo_yActivar_rehaceSoloLoPendiente() = runTest {
        val pendiente = saveTask(TaskInput("Pendiente", dueDate = today.plusDays(2), reminder = ReminderOffset.AT_TIME))
        val hecha = saveTask(TaskInput("Hecha", dueDate = today.plusDays(2), reminder = ReminderOffset.AT_TIME))
        env.setTaskDone("prog", hecha, true)
        val examen = (env.saveExam("prog", null, ExamInput("Final", date = today.plusDays(5), reminder = ReminderOffset.DAY_BEFORE)) as OrganizationResult.Success).value

        assertTrue(env.setRemindersEnabled(false))
        assertTrue(env.reminderScheduler.scheduled.isEmpty())
        assertNull("Apagado: el worker no muestra nada", env.getReminderNotice(task(pendiente)))

        // Con el ajuste apagado, guardar no programa.
        saveTask(TaskInput("Otra", dueDate = today.plusDays(4), reminder = ReminderOffset.AT_TIME))
        assertTrue(env.reminderScheduler.scheduled.isEmpty())

        assertTrue(env.setRemindersEnabled(true))
        assertTrue(task(pendiente) in env.reminderScheduler.scheduled)
        assertTrue(exam(examen) in env.reminderScheduler.scheduled)
        assertFalse("La completada no vuelve", task(hecha) in env.reminderScheduler.scheduled)
        assertEquals("Pendiente, examen y la guardada con el ajuste apagado", 3, env.reminderScheduler.scheduled.size)
    }

    @Test
    fun aviso_muestraLoQueCorresponde() = runTest {
        val id = saveTask(TaskInput("Informe", dueDate = today.plusDays(1), dueMinute = 600, reminder = ReminderOffset.HOUR_BEFORE))
        assertEquals(ReminderNotice(ReminderTarget.Kind.TASK, "Informe", today.plusDays(1), 600), env.getReminderNotice(task(id)))
        env.setTaskDone("prog", id, true)
        assertNull("Completada: no se avisa", env.getReminderNotice(task(id)))
        assertNull("Borrada o inexistente", env.getReminderNotice(task("no-existe")))
    }
}
