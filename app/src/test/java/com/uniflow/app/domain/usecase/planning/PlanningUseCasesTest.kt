package com.uniflow.app.domain.usecase.planning

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.domain.academicengine.Eligibility
import com.uniflow.app.domain.model.AcademicPeriodStatus
import com.uniflow.app.domain.model.AttemptStatus
import com.uniflow.app.domain.model.PeriodType
import com.uniflow.app.domain.model.RequirementKind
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

@RunWith(AndroidJUnit4::class)
class PlanningUseCasesTest {

    private lateinit var env: CurriculumTestEnvironment
    private val subjects = mutableMapOf<String, String>()
    private val placements = mutableMapOf<String, String>()

    @Before
    fun setUp() = runTest {
        env = CurriculumTestEnvironment()
        env.createProfileAndProgram("prog")
        env.selectProgram("prog")
        val version = env.adoptEmptyCurriculum("prog")
        val s1 = env.period(version, "Semestre 1")
        listOf("Programación I", "Programación II", "Matemática", "Física").forEach { name ->
            val placement = env.subject(version, s1, name)
            placements[name] = placement
            subjects[name] = env.curricula.getPlacedSubject(placement)!!.subject.id
        }
        env.requirement(placements.getValue("Programación II"), placements.getValue("Programación I") to RequirementKind.PASSED)
    }

    @After
    fun tearDown() = env.close()

    private suspend fun <T> Flow<T>.await(predicate: (T) -> Boolean): T =
        withContext(Dispatchers.Default) { withTimeout(5_000) { first(predicate) } }

    private suspend fun period(name: String, status: AcademicPeriodStatus = AcademicPeriodStatus.PLANNED): String =
        (env.createAcademicPeriod("prog", AcademicPeriodInput(name, PeriodType.SEMESTER, status = status)) as AcademicPeriodResult.Success).value.id

    private suspend fun plan(periodId: String, vararg names: String) =
        env.planSubjects("prog", periodId, names.map(subjects::getValue))

    @Test
    fun planificar_omiteAprobadasEnCursoYYaPlanificadas_ySinTocarElHistorial() = runTest {
        val p1 = period("2027 – I")
        env.registerAttempt("prog", subjects.getValue("Matemática"), AttemptInput(status = AttemptStatus.PASSED))
        env.registerAttempt("prog", subjects.getValue("Física"), AttemptInput(status = AttemptStatus.IN_PROGRESS))
        plan(p1, "Programación I")

        val result = plan(p1, "Programación I", "Programación II", "Matemática", "Física") as PlanningResult.Success
        assertTrue(result.value.added.isEmpty())
        assertEquals(listOf(subjects.getValue("Programación I")), result.value.skippedAlreadyPlanned)
        assertEquals(listOf(subjects.getValue("Matemática")), result.value.skippedApproved)
        assertEquals(listOf(subjects.getValue("Física")), result.value.skippedInProgress)
        // Sin excepciones: su requisito está planificado en el mismo período, no en uno anterior.
        assertEquals(listOf(subjects.getValue("Programación II")), result.value.skippedRequirements)

        assertEquals(1, env.planned.getPlanned("prog").size)
        assertNull("Planificar no crea intentos", env.records.getHistory("prog", subjects.getValue("Programación I")))
    }

    @Test
    fun soloSePlanificaEnPeriodosPlanificados() = runTest {
        val current = period("2026 – II", AcademicPeriodStatus.IN_PROGRESS)
        assertEquals(PlanningResult.PeriodNotPlannable, plan(current, "Programación I"))
        assertEquals(PlanningResult.PeriodNotPlannable, plan("no-existe", "Programación I"))
    }

    @Test
    fun unRequisitoPlanificadoAntes_permitePlanificarLaSiguiente() = runTest {
        val p1 = period("2027 – I")
        val p2 = period("2027 – II")
        assertTrue("Bloqueada hoy y sin nada planificado antes", (plan(p2, "Programación II") as PlanningResult.Success).value.added.isEmpty())

        plan(p1, "Programación I")
        assertEquals(listOf(subjects.getValue("Programación II")), (plan(p2, "Programación II") as PlanningResult.Success).value.added)

        val ready = env.observePlanning().await { (it as? PlanningState.Ready)?.periods?.sumOf { p -> p.entries.size } == 2 } as PlanningState.Ready
        assertEquals(listOf("2027 – I", "2027 – II"), ready.periods.map { it.period.name })
        val prog2 = ready.periods[1].entries.single()
        assertEquals("Se supone aprobada Programación I", Eligibility.AVAILABLE, prog2.eligibility)
        assertTrue(prog2.warnings.isEmpty())
        assertTrue("En el primer período no se ofrece", ready.periods[0].offered.none { it.name == "Programación II" })
        assertEquals(setOf("Matemática", "Física"), ready.candidates.map { it.name }.toSet())

        // Si luego se quita el requisito, la planificada queda con advertencia.
        env.removePlanned(env.planned.getPlanned("prog").first { it.subjectId == subjects.getValue("Programación I") }.id)
        val after = env.observePlanning().await { (it as? PlanningState.Ready)?.periods?.sumOf { p -> p.entries.size } == 1 } as PlanningState.Ready
        assertEquals("Programación I", after.periods.flatMap { it.entries }.single().warnings.single().requiredName)
    }

    @Test
    fun cargaMaxima_avisaDeSobrecarga() = runTest {
        val p1 = period("2027 – I")
        assertEquals(PlanningResult.Success(Unit), env.setMaxLoad("prog", 1))
        plan(p1, "Programación I", "Física")

        val ready = env.observePlanning().await { (it as? PlanningState.Ready)?.periods?.singleOrNull()?.entries?.size == 2 } as PlanningState.Ready
        assertEquals(1, ready.maxLoad)
        assertTrue("Superarla se permite con aviso", ready.periods.single().overloaded)
        assertEquals(PlanningResult.NotFound, env.setMaxLoad("prog", 0))
        assertEquals(PlanningResult.Success(Unit), env.setMaxLoad("prog", null))
    }

    @Test
    fun quitarYContarPorPeriodo() = runTest {
        val p1 = period("2027 – I")
        plan(p1, "Programación I", "Matemática")
        assertEquals(2, env.countPlannedInPeriod(p1))

        val id = env.planned.getPlanned("prog").first().id
        assertEquals(PlanningResult.Success(Unit), env.removePlanned(id))
        assertEquals(PlanningResult.NotFound, env.removePlanned(id))
        assertEquals(1, env.countPlannedInPeriod(p1))

        // Borrar el período quita su planificación.
        assertEquals(AcademicPeriodResult.Success(Unit), env.deleteAcademicPeriod(p1))
        assertTrue(env.planned.getPlanned("prog").isEmpty())
    }

    @Test
    fun soloSePlanificaEnLaParteDelAnioQueCorresponde() = runTest {
        // Las cuatro asignaturas del entorno están en "Semestre 1" (impar → 1.er semestre del año).
        val second = (env.createAcademicPeriod("prog", AcademicPeriodInput("2027 – II", PeriodType.SEMESTER, termOfYear = 2)) as AcademicPeriodResult.Success).value.id
        val first = (env.createAcademicPeriod("prog", AcademicPeriodInput("2028 – I", PeriodType.SEMESTER, termOfYear = 1)) as AcademicPeriodResult.Success).value.id

        val rejected = plan(second, "Matemática") as PlanningResult.Success
        assertEquals(listOf(subjects.getValue("Matemática")), rejected.value.skippedNotOffered)
        assertTrue((plan(first, "Matemática") as PlanningResult.Success).value.added.isNotEmpty())

        val ready = env.observePlanning().await { (it as? PlanningState.Ready)?.periods?.size == 2 } as PlanningState.Ready
        assertTrue("El 2.º semestre no ofrece asignaturas del Semestre 1", ready.periods.first { it.period.id == second }.offered.isEmpty())
        assertTrue(ready.periods.first { it.period.id == first }.offered.isNotEmpty())
    }

    @Test
    fun aLaVez_soloSePlanificanJuntas_yAvisaSiSeSeparan() = runTest {
        // Matemática y Física deben cursarse a la vez (#122), en los dos sentidos.
        env.requirement(placements.getValue("Matemática"), placements.getValue("Física") to RequirementKind.CONCURRENT)
        env.requirement(placements.getValue("Física"), placements.getValue("Matemática") to RequirementKind.CONCURRENT)
        val p1 = period("2027 – I")

        val offered = env.observePlanning().await { (it as? PlanningState.Ready)?.periods?.size == 1 } as PlanningState.Ready
        assertEquals(listOf("Física"), offered.periods.single().offeredTogether[subjects.getValue("Matemática")]?.map { it.name })

        val alone = plan(p1, "Matemática") as PlanningResult.Success
        assertTrue(alone.value.added.isEmpty())
        assertEquals(listOf(subjects.getValue("Matemática")), alone.value.skippedTogether)

        val both = plan(p1, "Matemática", "Física") as PlanningResult.Success
        assertEquals(setOf(subjects.getValue("Matemática"), subjects.getValue("Física")), both.value.added.toSet())
        val ready = env.observePlanning().await { (it as? PlanningState.Ready)?.periods?.singleOrNull()?.entries?.size == 2 } as PlanningState.Ready
        assertTrue(ready.periods.single().entries.all { it.warnings.isEmpty() && it.eligibility == Eligibility.AVAILABLE })

        // Si se quita una, la otra queda con aviso.
        env.removePlanned(env.planned.getPlanned("prog").first { it.subjectId == subjects.getValue("Física") }.id)
        val after = env.observePlanning().await { (it as? PlanningState.Ready)?.periods?.singleOrNull()?.entries?.size == 1 } as PlanningState.Ready
        val warning = after.periods.single().entries.single().warnings.single()
        assertEquals(RequirementKind.CONCURRENT, warning.kind)
        assertEquals("Física", warning.requiredName)
    }
}
