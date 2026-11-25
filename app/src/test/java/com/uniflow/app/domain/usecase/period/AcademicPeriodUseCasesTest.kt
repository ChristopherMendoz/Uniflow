package com.uniflow.app.domain.usecase.period

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.domain.common.DeleteOutcome
import com.uniflow.app.domain.model.AcademicPeriod
import com.uniflow.app.domain.model.AcademicPeriodStatus
import com.uniflow.app.domain.model.PeriodType
import com.uniflow.app.domain.repository.AcademicPeriodRepository
import com.uniflow.app.testing.CurriculumTestEnvironment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class AcademicPeriodUseCasesTest {

    private lateinit var env: CurriculumTestEnvironment

    @Before
    fun setUp() = runTest {
        env = CurriculumTestEnvironment()
        env.createProfileAndProgram("prog")
        env.createProfileAndProgram("prog2", name = "Otra carrera")
    }

    @After
    fun tearDown() = env.close()

    private fun input(
        name: String,
        start: LocalDate? = null,
        end: LocalDate? = null,
        status: AcademicPeriodStatus = AcademicPeriodStatus.PLANNED,
    ) = AcademicPeriodInput(name, PeriodType.SEMESTER, start, end, status)

    private suspend fun create(name: String, program: String = "prog"): AcademicPeriod =
        (env.createAcademicPeriod(program, input(name)) as AcademicPeriodResult.Success).value

    private suspend fun <T> Flow<T>.await(predicate: (T) -> Boolean): T =
        withContext(Dispatchers.Default) { withTimeout(5_000) { first(predicate) } }

    @Test
    fun crear_guardaElPeriodoEnSuPrograma() = runTest {
        val result = env.createAcademicPeriod(
            "prog",
            input("  2026 – I semestre ", LocalDate.of(2026, 2, 2), LocalDate.of(2026, 6, 30), AcademicPeriodStatus.IN_PROGRESS),
        )

        val period = (result as AcademicPeriodResult.Success).value
        assertEquals("2026 – I semestre", period.name)
        assertEquals("prog", period.studentProgramId)
        assertEquals(env.now, period.createdAt)
        assertEquals(period, env.periods.getPeriod(period.id))
        assertTrue(env.periods.getPeriods("prog2").isEmpty())
    }

    @Test
    fun crear_validaNombreFechasYPrograma() = runTest {
        assertEquals(
            AcademicPeriodResult.Invalid(setOf(AcademicPeriodValidationError.NAME_REQUIRED, AcademicPeriodValidationError.DATE_RANGE_INVALID)),
            env.createAcademicPeriod("prog", input("  ", LocalDate.of(2026, 6, 30), LocalDate.of(2026, 2, 2))),
        )
        assertEquals(AcademicPeriodResult.NotFound, env.createAcademicPeriod("no-existe", input("2026 – I")))
        // Inicio y fin el mismo día es válido.
        val sameDay = LocalDate.of(2026, 7, 1)
        assertTrue(env.createAcademicPeriod("prog", input("Intensivo", sameDay, sameDay)) is AcademicPeriodResult.Success)
    }

    @Test
    fun nombreRepetido_seRechazaSinDistinguirMayusculas_soloDentroDelPrograma() = runTest {
        create("2026 – I semestre")

        assertEquals(
            AcademicPeriodResult.Invalid(setOf(AcademicPeriodValidationError.NAME_DUPLICATE)),
            env.createAcademicPeriod("prog", input(" 2026 – i SEMESTRE")),
        )
        assertTrue("Otro programa puede usar el mismo nombre", env.createAcademicPeriod("prog2", input("2026 – I semestre")) is AcademicPeriodResult.Success)
    }

    @Test
    fun editar_cambiaLosDatos_permiteConservarSuNombre_yRechazaElDeOtro() = runTest {
        val first = create("2026 – I")
        create("2026 – II")

        val updated = env.updateAcademicPeriod(first.id, input("2026 – I", status = AcademicPeriodStatus.CLOSED))
        assertEquals(AcademicPeriodStatus.CLOSED, (updated as AcademicPeriodResult.Success).value.status)
        assertEquals("prog", updated.value.studentProgramId)

        assertEquals(
            AcademicPeriodResult.Invalid(setOf(AcademicPeriodValidationError.NAME_DUPLICATE)),
            env.updateAcademicPeriod(first.id, input("2026 – II")),
        )
        assertEquals(AcademicPeriodResult.NotFound, env.updateAcademicPeriod("no-existe", input("X")))
    }

    @Test
    fun cambiarEstado_cierraYReabre() = runTest {
        val period = create("2026 – I")

        val closed = env.setAcademicPeriodStatus(period.id, AcademicPeriodStatus.CLOSED)
        assertEquals(AcademicPeriodStatus.CLOSED, (closed as AcademicPeriodResult.Success).value.status)
        val reopened = env.setAcademicPeriodStatus(period.id, AcademicPeriodStatus.IN_PROGRESS)
        assertEquals(AcademicPeriodStatus.IN_PROGRESS, env.periods.getPeriod(period.id)?.status)
        assertTrue(reopened is AcademicPeriodResult.Success)
        assertEquals(AcademicPeriodResult.NotFound, env.setAcademicPeriodStatus("no-existe", AcademicPeriodStatus.CLOSED))
    }

    @Test
    fun variosPeriodosPuedenEstarEnCursoALaVez() = runTest {
        val a = create("2026 – I")
        val b = create("Curso de verano")
        env.setAcademicPeriodStatus(a.id, AcademicPeriodStatus.IN_PROGRESS)
        env.setAcademicPeriodStatus(b.id, AcademicPeriodStatus.IN_PROGRESS)

        assertEquals(2, env.periods.getPeriods("prog").count { it.status == AcademicPeriodStatus.IN_PROGRESS })
    }

    @Test
    fun eliminar_borraOInformaSiNoExiste() = runTest {
        val period = create("2026 – I")
        assertEquals(AcademicPeriodResult.Success(Unit), env.deleteAcademicPeriod(period.id))
        assertEquals(AcademicPeriodResult.NotFound, env.deleteAcademicPeriod(period.id))
    }

    @Test
    fun eliminar_bloqueadoPorDatosDependientes() = runTest {
        val blocking = CurriculumTestEnvironment(wrapPeriods = { real ->
            object : AcademicPeriodRepository by real {
                override suspend fun deletePeriod(id: String) = DeleteOutcome.BLOCKED
            }
        })
        try {
            assertEquals(AcademicPeriodResult.Blocked, blocking.deleteAcademicPeriod("cualquiera"))
        } finally {
            blocking.close()
        }
    }

    @Test
    fun observar_muestraSoloLosPeriodosDelProgramaActual() = runTest {
        create("Del programa 1", program = "prog")
        create("Del programa 2", program = "prog2")

        assertEquals(AcademicPeriodsState.NoActiveProgram, env.observeAcademicPeriods().await { true })

        env.selectProgram("prog")
        val first = env.observeAcademicPeriods().await { it is AcademicPeriodsState.Ready } as AcademicPeriodsState.Ready
        assertEquals(listOf("Del programa 1"), first.periods.map { it.name })

        env.selectProgram("prog2")
        val second = env.observeAcademicPeriods().await { (it as? AcademicPeriodsState.Ready)?.program?.id == "prog2" }
        assertEquals(listOf("Del programa 2"), (second as AcademicPeriodsState.Ready).periods.map { it.name })
    }
}
