package com.uniflow.app.domain.usecase.planning

import com.uniflow.app.domain.academicengine.AlternativeCheck
import com.uniflow.app.domain.academicengine.ConditionCheck
import com.uniflow.app.domain.academicengine.Eligibility
import com.uniflow.app.domain.academicengine.SubjectEligibility
import com.uniflow.app.domain.academicengine.SubjectStanding
import com.uniflow.app.domain.model.AcademicPeriod
import com.uniflow.app.domain.model.AcademicPeriodStatus
import com.uniflow.app.domain.model.CurriculumPeriod
import com.uniflow.app.domain.model.PeriodType
import com.uniflow.app.domain.model.RequirementKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/** Estimación de graduación (#36) con un motor de requisitos simplificado: solo prerrequisitos. */
class GraduationEstimatorTest {

    private val semesters = (1..4).associateWith { CurriculumPeriod("cp$it", "v", "Semestre $it", it, PeriodType.SEMESTER) }

    /** Nombre → (semestre del plan, prerrequisitos). */
    private val plan = linkedMapOf(
        "A" to (1 to emptyList()),
        "C" to (1 to emptyList()),
        "B" to (2 to listOf("A")),
        "D" to (3 to listOf("B")),
    )

    private val subjects get() = plan.map { (name, info) -> EstimatorSubject("cs-$name", name, name, semesters[info.first]) }

    private fun evaluator(
        approved: Set<String> = emptySet(),
        inProgress: Set<String> = emptySet(),
        requirements: Map<String, List<String>> = plan.mapValues { it.value.second },
    ): (Set<String>) -> Map<String, SubjectEligibility> = { assumed ->
        val ok = approved + assumed
        requirements.keys.associate { name ->
            val eligibility = when {
                name in ok -> Eligibility.APPROVED
                name in inProgress -> Eligibility.IN_PROGRESS
                requirements.getValue(name).all { it in ok } -> Eligibility.AVAILABLE
                else -> Eligibility.BLOCKED
            }
            "cs-$name" to SubjectEligibility("cs-$name", eligibility, emptyList(), SubjectStanding())
        }
    }

    private fun period(id: String, term: Int?, start: LocalDate?, status: AcademicPeriodStatus = AcademicPeriodStatus.CLOSED) =
        AcademicPeriod(id, "prog", id, PeriodType.SEMESTER, start, null, status, Instant.EPOCH, Instant.EPOCH, term)

    private fun planned(period: AcademicPeriod, vararg names: String) = PlannedPeriod(
        period = period,
        entries = names.map { PlannedEntry("pc-$it", it, "cs-$it", it, Eligibility.AVAILABLE, emptyList()) },
    )

    private fun estimate(
        evaluate: (Set<String>) -> Map<String, SubjectEligibility> = evaluator(),
        periods: List<AcademicPeriod> = listOf(period("2026-I", 1, LocalDate.of(2026, 2, 1))),
        planned: List<PlannedPeriod> = emptyList(),
        maxLoad: Int? = 2,
        list: List<EstimatorSubject> = subjects,
    ) = GraduationEstimator.estimate(list, evaluate(emptySet()), evaluate, periods, planned, maxLoad)

    @Test
    fun todoAprobado_completo() {
        assertEquals(GraduationEstimate.Complete, estimate(evaluate = evaluator(approved = plan.keys)))
    }

    @Test
    fun sinCargaMaxima_noEstima() {
        assertEquals(GraduationEstimate.NeedsMaxLoad, estimate(maxLoad = null))
    }

    @Test
    fun sinParteDelAnio_pideIndicarla() {
        assertEquals(GraduationEstimate.NeedsReferencePeriod, estimate(periods = listOf(period("2026-I", null, null))))
        assertEquals(GraduationEstimate.NeedsReferencePeriod, estimate(periods = emptyList()))
    }

    @Test
    fun simula_conOfertaRequisitosYAnio() {
        val result = estimate() as GraduationEstimate.Estimated
        // 2.º 2026: nada (B exige A); 1.º 2027: A y C; 2.º 2027: B; 1.º 2028: D.
        assertEquals(listOf(emptyList(), listOf("A", "C"), listOf("B"), listOf("D")), result.simulated.map { it.subjectNames })
        assertEquals(listOf(2 to 2026, 1 to 2027, 2 to 2027, 1 to 2028), result.simulated.map { it.term to it.year })
        assertEquals(4, result.periodsRemaining)
        assertEquals(FinishPeriod.Simulated(1, 2028), result.finish)
        assertEquals("2026-I", result.referencePeriodName)
    }

    @Test
    fun respetaCargaMaxima_yPrioridadDelPlan() {
        val result = estimate(maxLoad = 1) as GraduationEstimate.Estimated
        // Con una por período: A antes que C (orden del plan).
        assertEquals(listOf(emptyList(), listOf("A"), listOf("B"), listOf("C"), emptyList(), listOf("D")), result.simulated.map { it.subjectNames })
        assertTrue(result.simulated.all { it.subjectNames.size <= 1 })
    }

    @Test
    fun cuentaLoPlanificado_yContinuaDespues() {
        val next = period("2027-I", 1, LocalDate.of(2027, 2, 1), AcademicPeriodStatus.PLANNED)
        val emptyPlanned = period("2027-II", 2, LocalDate.of(2027, 8, 1), AcademicPeriodStatus.PLANNED)
        val result = estimate(
            periods = listOf(period("2026-I", 1, LocalDate.of(2026, 2, 1)), next, emptyPlanned),
            planned = listOf(planned(next, "A", "C"), planned(emptyPlanned)),
        ) as GraduationEstimate.Estimated
        assertEquals(1, result.plannedPeriodsUsed)
        // El planificado vacío no cuenta: la simulación sigue tras 2027-I.
        assertEquals("2027-I", result.referencePeriodName)
        assertEquals(listOf(listOf("B"), listOf("D")), result.simulated.map { it.subjectNames })
        assertEquals(3, result.periodsRemaining)
        assertEquals(FinishPeriod.Simulated(1, 2028), result.finish)
    }

    @Test
    fun todoPlanificado_terminaEnElUltimoPlanificado() {
        val p1 = period("2027-I", 1, null, AcademicPeriodStatus.PLANNED)
        val p2 = period("2027-II", 2, null, AcademicPeriodStatus.PLANNED)
        val result = estimate(periods = listOf(p1, p2), planned = listOf(planned(p1, "A", "C"), planned(p2, "B", "D"))) as GraduationEstimate.Estimated
        assertEquals(2, result.periodsRemaining)
        assertEquals(FinishPeriod.Planned("2027-II"), result.finish)
        assertTrue(result.simulated.isEmpty())
    }

    @Test
    fun soloQuedaLoEnCurso_terminaAlAcabarElActual() {
        val result = estimate(evaluate = evaluator(approved = setOf("A", "C", "B"), inProgress = setOf("D"))) as GraduationEstimate.Estimated
        assertEquals(FinishPeriod.Current, result.finish)
        assertEquals(0, result.periodsRemaining)
        assertEquals(1, result.inProgressAssumed)
    }

    @Test
    fun loEnCursoSeSuponeAprobado() {
        val result = estimate(evaluate = evaluator(approved = setOf("C"), inProgress = setOf("A"))) as GraduationEstimate.Estimated
        // B ya se puede en el 2.º semestre de 2026 porque A se aprueba al terminar el actual.
        assertEquals(listOf(listOf("B"), listOf("D")), result.simulated.map { it.subjectNames })
    }

    @Test
    fun requisitosImposibles_inalcanzable() {
        val requirements = mapOf("X" to listOf("Y"), "Y" to listOf("X"))
        val list = listOf(EstimatorSubject("cs-X", "X", "X", semesters[1]), EstimatorSubject("cs-Y", "Y", "Y", semesters[2]))
        val result = estimate(evaluate = evaluator(requirements = requirements), list = list)
        assertEquals(GraduationEstimate.Unreachable(listOf("X", "Y")), result)
    }

    @Test
    fun sinFechas_estimaSinAnio() {
        val result = estimate(periods = listOf(period("2026-I", 1, null))) as GraduationEstimate.Estimated
        assertEquals(FinishPeriod.Simulated(1, null), result.finish)
        assertEquals(4, result.periodsRemaining)
    }

    /** Como [evaluator], pero A y C deben cursarse a la vez (#122) mientras ninguna esté aprobada. */
    private fun togetherEvaluator(): (Set<String>) -> Map<String, SubjectEligibility> = { assumed ->
        evaluator()(assumed).mapValues { (id, result) ->
            val partner = mapOf("cs-A" to "cs-C", "cs-C" to "cs-A")[id]
            if (partner == null || result.eligibility != Eligibility.AVAILABLE || partner.removePrefix("cs-") in assumed) {
                result
            } else {
                val condition = ConditionCheck(RequirementKind.CONCURRENT, partner, false, null, false, false, together = true)
                result.copy(alternatives = listOf(AlternativeCheck(listOf(condition))))
            }
        }
    }

    @Test
    fun aLaVez_entranJuntasOEsperan() {
        val result = estimate(evaluate = togetherEvaluator(), maxLoad = 2) as GraduationEstimate.Estimated
        assertEquals(listOf(emptyList(), listOf("A", "C"), listOf("B"), listOf("D")), result.simulated.map { it.subjectNames })
    }

    @Test
    fun aLaVez_siNoCabenJuntas_inalcanzable() {
        // Con una por período nunca se pueden llevar A y C a la vez (B y D dependen de A).
        val result = estimate(evaluate = togetherEvaluator(), maxLoad = 1)
        assertEquals(GraduationEstimate.Unreachable(listOf("A", "C", "B", "D")), result)
    }
}
