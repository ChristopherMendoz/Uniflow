package com.uniflow.app.domain.usecase.schedule

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.domain.model.AcademicPeriodStatus
import com.uniflow.app.domain.model.AttemptStatus
import com.uniflow.app.domain.model.PeriodType
import com.uniflow.app.domain.model.ScheduleStatus
import com.uniflow.app.domain.usecase.period.AcademicPeriodInput
import com.uniflow.app.domain.usecase.period.AcademicPeriodResult
import com.uniflow.app.domain.usecase.record.AttemptInput
import com.uniflow.app.testing.CurriculumTestEnvironment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.TUESDAY

/** Horarios (#37) con Room real: pertenencia, validación, choques y borrados. */
@RunWith(AndroidJUnit4::class)
class ScheduleUseCasesTest {

    private lateinit var env: CurriculumTestEnvironment
    private lateinit var calculo: String
    private lateinit var fisica: String
    private lateinit var aprobada: String
    private lateinit var current: String
    private lateinit var next: String

    @Before
    fun setUp() = runTest {
        env = CurriculumTestEnvironment()
        env.createProfileAndProgram("prog")
        env.createProfileAndProgram("otro", "Otro programa")
        env.selectProgram("prog")
        val version = env.adoptEmptyCurriculum("prog")
        val s1 = env.period(version, "Semestre 1")
        calculo = subjectId(env.subject(version, s1, "Cálculo", "MAT-1"))
        fisica = subjectId(env.subject(version, s1, "Física"))
        aprobada = subjectId(env.subject(version, s1, "Introducción"))
        current = period("2026 – I", AcademicPeriodStatus.IN_PROGRESS)
        next = period("2026 – II", AcademicPeriodStatus.PLANNED)
        env.registerAttempt("prog", fisica, AttemptInput(current, AttemptStatus.IN_PROGRESS))
        env.registerAttempt("prog", aprobada, AttemptInput(status = AttemptStatus.PASSED))
    }

    @After
    fun tearDown() = env.close()

    private suspend fun subjectId(placement: String) = env.curricula.getPlacedSubject(placement)!!.subject.id

    private suspend fun period(name: String, status: AcademicPeriodStatus, program: String = "prog") =
        (env.createAcademicPeriod(program, AcademicPeriodInput(name, PeriodType.SEMESTER, status = status)) as AcademicPeriodResult.Success).value.id

    private suspend fun <T> Flow<T>.await(predicate: (T) -> Boolean): T =
        withContext(Dispatchers.Default) { withTimeout(5_000) { first(predicate) } }

    private fun input(subjectId: String?, start: Int, end: Int, title: String = "", day: java.time.DayOfWeek = MONDAY) =
        ScheduleBlockInput(subjectId = subjectId, title = title, dayOfWeek = day, startMinute = start, endMinute = end)

    private suspend fun save(input: ScheduleBlockInput, periodId: String = current, blockId: String? = null, program: String = "prog") =
        env.saveScheduleBlock(program, periodId, blockId, input)

    @Test
    fun primerBloque_creaElHorarioProvisional_ySeVeEnElPeriodoEnCurso() = runTest {
        val result = save(input(calculo, 480, 600).copy(location = " Aula 3 ", groupLabel = "A"))
        assertTrue(result is ScheduleResult.Success)

        val ready = env.observeSchedule(null).await { it is ScheduleState.Ready && it.overview.entries.isNotEmpty() } as ScheduleState.Ready
        val overview = ready.overview
        assertEquals("Por defecto, el período en curso", current, overview.period.id)
        assertEquals(ScheduleStatus.PROVISIONAL, overview.schedule?.status)
        val entry = overview.entries.single()
        assertEquals("Cálculo", entry.name)
        assertEquals("MAT-1", entry.code)
        assertEquals("Aula 3", entry.block.location)
        assertNull(entry.block.title)
        assertEquals(listOf(current, next), overview.periods.map { it.id })
    }

    @Test
    fun choques_seMarcanEnAmbosBloques_peroSeGuardan() = runTest {
        val a = (save(input(calculo, 480, 600)) as ScheduleResult.Success).value
        val b = (save(input(null, 540, 660, title = "Trabajo")) as ScheduleResult.Success).value
        save(input(fisica, 600, 720, day = TUESDAY))

        val overview = (env.observeSchedule(current).await { it is ScheduleState.Ready && it.overview.entries.size == 3 } as ScheduleState.Ready).overview
        val byId = overview.entries.associateBy { it.block.id }
        assertEquals(listOf(b), byId.getValue(a).conflictsWith)
        assertEquals(listOf(a), byId.getValue(b).conflictsWith)
        assertEquals("Trabajo", byId.getValue(b).name)
        assertEquals(2, overview.conflictCount)
    }

    @Test
    fun validaciones_yAsignaturaFueraDelPlan() = runTest {
        assertEquals(ScheduleResult.Invalid(setOf(ScheduleBlockError.INVALID_TIME)), save(input(calculo, 600, 600)))
        assertEquals(ScheduleResult.Invalid(setOf(ScheduleBlockError.NAME_REQUIRED)), save(input(null, 480, 600, title = " ")))
        assertEquals(ScheduleResult.Invalid(setOf(ScheduleBlockError.SUBJECT_NOT_IN_PLAN)), save(input("no-existe", 480, 600)))
        assertNull("Nada inválido crea el horario", env.schedules.getSchedule(current))
    }

    @Test
    fun programasDistintos_noSeMezclan() = runTest {
        val ajeno = period("Ajeno", AcademicPeriodStatus.IN_PROGRESS, program = "otro")
        assertEquals("Período de otro programa", ScheduleResult.NotFound, save(input(calculo, 480, 600), periodId = ajeno))
        assertEquals(ScheduleResult.NotFound, env.setScheduleStatus("prog", ajeno, ScheduleStatus.CONFIRMED))
        assertEquals(ScheduleResult.NotFound, env.getScheduleBlockForm("prog", ajeno, null))

        // Un bloque de otro período no se edita desde este.
        val block = (save(input(calculo, 480, 600)) as ScheduleResult.Success).value
        assertEquals(ScheduleResult.NotFound, save(input(calculo, 500, 600), periodId = next, blockId = block))

        // Pedir el período ajeno desde el programa actual muestra uno propio.
        val overview = (env.observeSchedule(ajeno).await { it is ScheduleState.Ready } as ScheduleState.Ready).overview
        assertEquals(current, overview.period.id)
    }

    @Test
    fun editar_conservaLaCreacion_yPasarAActividadQuitaLaAsignatura() = runTest {
        val id = (save(input(calculo, 480, 600)) as ScheduleResult.Success).value
        val created = env.schedules.getBlock(id)!!
        assertTrue(save(input(null, 420, 540, title = "Tutoría"), blockId = id) is ScheduleResult.Success)
        val updated = env.schedules.getBlock(id)!!
        assertNull(updated.subjectId)
        assertEquals("Tutoría", updated.title)
        assertEquals(420, updated.startMinute)
        assertEquals(created.createdAt, updated.createdAt)
        assertEquals(1, env.schedules.getBlocks(current).size)
    }

    @Test
    fun estado_seCreaOSeCambia_yEliminarBloque() = runTest {
        assertEquals(ScheduleResult.Success(Unit), env.setScheduleStatus("prog", next, ScheduleStatus.CONFIRMED))
        assertEquals(ScheduleStatus.CONFIRMED, env.schedules.getSchedule(next)?.status)
        assertEquals(ScheduleResult.Success(Unit), env.setScheduleStatus("prog", next, ScheduleStatus.PROVISIONAL))
        assertEquals(ScheduleStatus.PROVISIONAL, env.schedules.getSchedule(next)?.status)

        val id = (save(input(calculo, 480, 600), periodId = next) as ScheduleResult.Success).value
        assertEquals("Reutiliza el horario existente", ScheduleStatus.PROVISIONAL, env.schedules.getSchedule(next)?.status)
        assertEquals(1, env.countScheduleBlocks(next))
        assertEquals(ScheduleResult.Success(Unit), env.deleteScheduleBlock(id))
        assertEquals(ScheduleResult.NotFound, env.deleteScheduleBlock(id))
        assertEquals(0, env.countScheduleBlocks(next))
    }

    @Test
    fun formulario_sugierePrimeroLasDelPeriodo_yOmiteLasAprobadas() = runTest {
        val context = (env.getScheduleBlockForm("prog", current, null) as ScheduleResult.Success).value
        assertEquals(listOf(fisica, calculo), context.subjects.map { it.subjectId })
        assertEquals(SubjectHint.IN_PROGRESS_HERE, context.subjects.first().hint)
        assertNull(context.subjects.last().hint)

        val existing = (save(input(calculo, 480, 600)) as ScheduleResult.Success).value
        val edit = (env.getScheduleBlockForm("prog", current, existing) as ScheduleResult.Success).value
        assertEquals(existing, edit.block?.id)
        assertTrue("Sin sí mismo entre los demás", edit.others.isEmpty())
    }

    @Test
    fun borrarElPeriodo_borraSuHorario() = runTest {
        save(input(calculo, 480, 600), periodId = next)
        env.deleteAcademicPeriod(next)
        assertNull(env.schedules.getSchedule(next))
        assertEquals(0, env.countScheduleBlocks(next))
    }

    @Test
    fun sinPeriodos_loIndica() = runTest {
        env.createProfileAndProgram("vacio", "Sin períodos")
        env.selectProgram("vacio")
        assertEquals(ScheduleState.NoPeriods("vacio"), env.observeSchedule(null).await { it !is ScheduleState.Ready })
    }
}
