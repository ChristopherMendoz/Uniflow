package com.uniflow.app.domain.usecase.planning

import com.uniflow.app.domain.academicengine.Eligibility
import com.uniflow.app.domain.academicengine.SubjectEligibility
import com.uniflow.app.domain.model.AcademicPeriod
import com.uniflow.app.domain.model.AcademicPeriodStatus
import com.uniflow.app.domain.model.CurriculumPeriod
import com.uniflow.app.domain.model.OfferingRule
import com.uniflow.app.domain.model.PeriodType

/*
 * Estimación de graduación (#36, PRODUCT_SPEC §5.4 y §6.10, PROJECT_DEFINITION §7.7).
 *
 * Es una proyección orientativa, nunca una fecha oficial. Decisiones del usuario (2026-11-25):
 * - Muestra cuántos períodos faltan y, si los períodos tienen fechas, el año aproximado.
 * - Sin carga máxima configurada no estima: la pide.
 * - Respeta lo planificado: primero cuenta los períodos «planificados» con asignaturas, tal como
 *   están; después simula períodos regulares (sin veranos ni intensivos).
 *
 * Supuestos, todos visibles en la interfaz:
 * - Se aprueba todo a la primera; lo que está en curso se aprueba al terminar su período.
 * - Cada período simulado lleva hasta la carga máxima de lo que ya se puede cursar: requisitos
 *   cumplidos con lo aprobado antes y oferta según la parte del año (#92).
 * - Se priorizan las asignaturas de los primeros períodos del plan.
 * - El primer período simulado es el siguiente al último período con parte del año indicada.
 */

/** Un período simulado: [term] = parte del año (`null` si no aplica) y [year] si se conoce. */
data class SimulatedPeriod(
    val term: Int?,
    val year: Int?,
    val subjectNames: List<String>,
)

/** Período en que terminarías. */
sealed interface FinishPeriod {
    /** Al terminar lo que estás cursando ahora. */
    data object Current : FinishPeriod

    /** En uno de tus períodos planificados. */
    data class Planned(val name: String) : FinishPeriod

    /** En un período simulado. */
    data class Simulated(val term: Int?, val year: Int?) : FinishPeriod
}

sealed interface GraduationEstimate {
    /** Todas las asignaturas del plan están aprobadas o convalidadas. */
    data object Complete : GraduationEstimate

    /** Falta la carga máxima por período: sin ella no se estima. */
    data object NeedsMaxLoad : GraduationEstimate

    /** El plan va por semestres, cuatrimestres o trimestres y ningún período indica su parte del año. */
    data object NeedsReferencePeriod : GraduationEstimate

    /** Hay asignaturas que no se pueden cursar nunca con estos datos (requisitos u oferta). */
    data class Unreachable(val subjectNames: List<String>) : GraduationEstimate

    /**
     * [periodsRemaining]: períodos futuros necesarios (planificados + simulados), sin contar los en
     * curso. [periodType]: tipo de los períodos simulados; `null` si el plan no lo indica.
     */
    data class Estimated(
        val periodsRemaining: Int,
        val finish: FinishPeriod,
        val periodType: PeriodType?,
        val maxLoad: Int,
        val simulated: List<SimulatedPeriod>,
        /** Períodos planificados que se cuentan tal como están. */
        val plannedPeriodsUsed: Int,
        /** Asignaturas en curso que se suponen aprobadas. */
        val inProgressAssumed: Int,
        /** Período tras el que empieza la simulación; `null` si no hizo falta. */
        val referencePeriodName: String?,
        /** Hay asignaturas planificadas con avisos (requisitos u oferta): podrían no cursarse ahí. */
        val plannedWithWarnings: Boolean,
    ) : GraduationEstimate
}

/** Una asignatura del plan, en orden del plan (los primeros períodos primero). */
data class EstimatorSubject(
    val curriculumSubjectId: String,
    val subjectId: String,
    val name: String,
    val curricularPeriod: CurriculumPeriod?,
)

object GraduationEstimator {

    /** Límite de seguridad: más períodos que esto se trata como inalcanzable. */
    private const val MAX_SIMULATED = 100

    /**
     * @param subjects asignaturas del plan, en orden del plan.
     * @param today elegibilidad actual, sin supuestos.
     * @param evaluate reevalúa suponiendo aprobadas las asignaturas dadas (por ID de asignatura).
     * @param periods períodos reales del programa, en orden cronológico.
     * @param planned períodos de la planificación (#33).
     */
    fun estimate(
        subjects: List<EstimatorSubject>,
        today: Map<String, SubjectEligibility>,
        evaluate: (Set<String>) -> Map<String, SubjectEligibility>,
        periods: List<AcademicPeriod>,
        planned: List<PlannedPeriod>,
        maxLoad: Int?,
    ): GraduationEstimate {
        val statusOf = { s: EstimatorSubject -> today[s.curriculumSubjectId]?.eligibility }
        val inProgress = subjects.filter { statusOf(it) == Eligibility.IN_PROGRESS }
        val open = subjects.filter { statusOf(it) != Eligibility.APPROVED && statusOf(it) != Eligibility.IN_PROGRESS }
        if (open.isEmpty() && inProgress.isEmpty()) return GraduationEstimate.Complete
        if (maxLoad == null) return GraduationEstimate.NeedsMaxLoad

        // Lo planificado en períodos «planificados» se cuenta tal como está.
        val usedPlanned = planned.filter { it.period.status == AcademicPeriodStatus.PLANNED && it.entries.isNotEmpty() }
        val plannedSubjects = usedPlanned.flatMap { p -> p.entries.map { it.subjectId } }.toSet()
        val assumed = (inProgress.map { it.subjectId } + plannedSubjects).toMutableSet()
        val pending = open.filter { it.subjectId !in assumed }.toMutableList()
        val plannedWithWarnings = usedPlanned.any { p -> p.entries.any { it.warnings.isNotEmpty() || it.notOffered } }

        fun estimated(simulated: List<SimulatedPeriod>, type: PeriodType?, reference: String?) = GraduationEstimate.Estimated(
            periodsRemaining = usedPlanned.size + simulated.size,
            finish = simulated.lastOrNull()?.let { FinishPeriod.Simulated(it.term, it.year) }
                ?: usedPlanned.lastOrNull()?.let { FinishPeriod.Planned(it.period.name) }
                ?: FinishPeriod.Current,
            periodType = type,
            maxLoad = maxLoad,
            simulated = simulated,
            plannedPeriodsUsed = usedPlanned.size,
            inProgressAssumed = inProgress.size,
            referencePeriodName = reference,
            plannedWithWarnings = plannedWithWarnings,
        )
        val type = cadenceType(subjects)
        if (pending.isEmpty()) return estimated(emptyList(), type, null)

        // Los planificados vacíos no cuentan: la simulación ocupa su lugar.
        val emptyPlanned = planned.filter { it.period.status == AcademicPeriodStatus.PLANNED && it.entries.isEmpty() }.map { it.period.id }.toSet()
        val known = periods.filter { it.id !in emptyPlanned }
        val terms = type?.let(OfferingRule::termsPerYear)
        val reference = when {
            type == null -> null
            terms != null -> known.lastOrNull { it.periodType == type && it.termOfYear != null }
                ?: return GraduationEstimate.NeedsReferencePeriod
            else -> known.lastOrNull { it.periodType == type }
        }
        val referenceYear = (reference?.startDate ?: reference?.endDate)?.year
        val referenceTerm = reference?.termOfYear

        val simulated = mutableListOf<SimulatedPeriod>()
        var idle = 0
        while (pending.isNotEmpty()) {
            if (simulated.size >= MAX_SIMULATED) return GraduationEstimate.Unreachable(pending.map { it.name })
            val index = simulated.size + 1
            val (term, year) = when {
                terms != null && referenceTerm != null -> {
                    val step = referenceTerm - 1 + index
                    (step % terms + 1) to referenceYear?.plus(step / terms)
                }
                type == PeriodType.YEAR -> null to referenceYear?.plus(index)
                else -> null to null
            }
            val evaluation = evaluate(assumed)
            val available = pending.filter { subject ->
                evaluation[subject.curriculumSubjectId]?.eligibility == Eligibility.AVAILABLE &&
                    (type == null || OfferingRule.isOffered(subject.curricularPeriod, type, term) != false)
            }
            val picked = pickTogether(available, evaluation, maxLoad)
            if (picked.isEmpty()) {
                // Sin avance en un año completo de partes: no se puede cursar lo que queda.
                idle++
                if (idle >= (terms ?: 1)) return GraduationEstimate.Unreachable(pending.map { it.name })
            } else {
                idle = 0
                assumed += picked.map { it.subjectId }
                pending -= picked.toSet()
            }
            simulated += SimulatedPeriod(term, year, picked.map { it.name })
        }
        return estimated(simulated, type, reference?.name)
    }

    /**
     * Hasta [maxLoad] de [available], en orden, sin separar las que deben llevarse a la vez (#122):
     * cada una entra con sus parejas o no entra.
     */
    private fun pickTogether(available: List<EstimatorSubject>, evaluation: Map<String, SubjectEligibility>, maxLoad: Int): List<EstimatorSubject> {
        val byPlacement = available.associateBy { it.curriculumSubjectId }
        val picked = linkedSetOf<EstimatorSubject>()
        for (subject in available) {
            if (subject in picked) continue
            val group = linkedSetOf(subject)
            val queue = ArrayDeque(listOf(subject))
            var complete = true
            while (queue.isNotEmpty()) {
                for (placement in evaluation[queue.removeFirst().curriculumSubjectId]?.togetherWith.orEmpty()) {
                    val partner = byPlacement[placement]
                    if (partner == null) complete = false else if (group.add(partner)) queue += partner
                }
            }
            val missing = group.filter { it !in picked }
            if (complete && picked.size + missing.size <= maxLoad) picked += missing
        }
        return picked.toList()
    }

    /** Tipo de período más frecuente en el plan; `null` si ninguna asignatura tiene período. */
    private fun cadenceType(subjects: List<EstimatorSubject>): PeriodType? =
        subjects.mapNotNull { it.curricularPeriod?.periodType }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
}
