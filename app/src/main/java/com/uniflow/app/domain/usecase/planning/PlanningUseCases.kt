package com.uniflow.app.domain.usecase.planning

import com.uniflow.app.domain.academicengine.Eligibility
import com.uniflow.app.domain.academicengine.SubjectEligibility
import com.uniflow.app.domain.common.IdGenerator
import com.uniflow.app.domain.common.TransactionRunner
import com.uniflow.app.domain.model.AcademicPeriod
import com.uniflow.app.domain.model.AcademicPeriodStatus
import com.uniflow.app.domain.model.AttemptStatus
import com.uniflow.app.domain.model.CurriculumPeriod
import com.uniflow.app.domain.model.OfferingRule
import com.uniflow.app.domain.model.PlannedCourse
import com.uniflow.app.domain.model.RequirementKind
import com.uniflow.app.domain.repository.AcademicPeriodRepository
import com.uniflow.app.domain.repository.PlannedCourseRepository
import com.uniflow.app.domain.repository.StudentProgramRepository
import com.uniflow.app.domain.usecase.eligibility.EligibilityState
import com.uniflow.app.domain.usecase.eligibility.ObserveEligibilityUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import java.time.Clock
import javax.inject.Inject

/*
 * Planificación de asignaturas en períodos futuros (DATABASE_SCHEMA §3.7, PRODUCT_SPEC §5.4).
 *
 * Reglas (decididas por el usuario):
 * - Solo se planifica en períodos con estado «planificado» (futuros).
 * - Una asignatura se planifica una vez por programa; no se planifican las aprobadas, convalidadas
 *   ni las en curso.
 * - **Sin excepciones** (#34 descartado): una asignatura solo se planifica en un período si cada
 *   requisito ya se cumple o está planificado en un período **anterior**, que se supone aprobado
 *   (escenario de #35). Prerrequisitos y correquisitos siempre deben cumplirse.
 * - Solo en un período de la parte del año que le corresponde (#92).
 * - Carga máxima por período, configurable por programa (#35): superarla se permite con aviso.
 * - Planificar nunca crea intentos ni modifica el historial.
 */

/** Resultado de planificar varias asignaturas, por ID de asignatura. */
data class PlanResult(
    val added: List<String> = emptyList(),
    val skippedApproved: List<String> = emptyList(),
    val skippedInProgress: List<String> = emptyList(),
    val skippedAlreadyPlanned: List<String> = emptyList(),
    /** No se ofrecen en la parte del año del período (#92). */
    val skippedNotOffered: List<String> = emptyList(),
    /** Requisitos sin cumplir aunque se apruebe lo planificado antes. */
    val skippedRequirements: List<String> = emptyList(),
    /** Deben llevarse a la vez (#122) con otra que no se eligió ni está planificada en el período. */
    val skippedTogether: List<String> = emptyList(),
    /** No están en el plan actual. */
    val skippedOther: List<String> = emptyList(),
) {
    val skippedCount: Int
        get() = skippedApproved.size + skippedInProgress.size + skippedAlreadyPlanned.size +
            skippedNotOffered.size + skippedRequirements.size + skippedTogether.size + skippedOther.size
}

sealed interface PlanningResult<out T> {
    data class Success<T>(val value: T) : PlanningResult<T>

    /** El período no existe, es de otro programa o no está «planificado». */
    data object PeriodNotPlannable : PlanningResult<Nothing>
    data object NotFound : PlanningResult<Nothing>
}

/** Requisito que falta a una asignatura planificada aunque se apruebe lo planificado antes. */
data class PlanWarning(
    val kind: RequirementKind,
    val requiredName: String,
    val requiredStatus: AttemptStatus?,
    val requiredInProgress: Boolean,
    /** Período en que está planificada la requerida; `null` si no lo está. */
    val requiredPlannedIn: String?,
)

/** Asignatura que debe llevarse en el mismo período que otra (cursar a la vez, #122). */
data class PlanPartner(val subjectId: String, val name: String)

data class PlannedEntry(
    val plannedCourseId: String,
    val subjectId: String,
    /** `null` si la asignatura ya no está en el plan actual (p. ej. tras cambiar de versión). */
    val curriculumSubjectId: String?,
    val name: String?,
    /** Elegibilidad en este período, suponiendo aprobado lo planificado antes; `null` si no está en el plan. */
    val eligibility: Eligibility?,
    /**
     * Requisitos que no se cumplen ni con lo planificado antes. Normalmente vacía: aparece si se
     * quitó o movió un requisito después de planificar esta asignatura.
     */
    val warnings: List<PlanWarning>,
    /** No se ofrece en la parte del año del período (p. ej. se planificó antes de indicarla). */
    val notOffered: Boolean = false,
    /** Ya está aprobada, convalidada o en curso hoy: sobra en la planificación. */
    val alreadyRegistered: Boolean = false,
)

/**
 * [offered]: candidatas que se pueden añadir a este período (parte del año y requisitos, suponiendo
 * aprobado lo planificado antes). [maxLoad]: carga máxima del programa; `null` = sin límite.
 */
data class PlannedPeriod(
    val period: AcademicPeriod,
    val entries: List<PlannedEntry>,
    val offered: List<PlanCandidate> = emptyList(),
    val maxLoad: Int? = null,
    /** Por ID de asignatura ofrecida: con cuáles debe llevarse en este período (#122). */
    val offeredTogether: Map<String, List<PlanPartner>> = emptyMap(),
) {
    /** Solo se añaden asignaturas a períodos «planificados». */
    val acceptsNew: Boolean get() = period.status == AcademicPeriodStatus.PLANNED

    /** Supera la carga máxima configurada (aviso, no bloqueo). */
    val overloaded: Boolean get() = maxLoad != null && entries.size > maxLoad
}

/** Asignatura que aún se puede planificar: del plan, sin aprobar ni convalidar, sin intento en curso y sin planificar. */
data class PlanCandidate(
    val subjectId: String,
    val curriculumSubjectId: String,
    val name: String,
    /** Período curricular del plan, para orientarse. */
    val curricularPeriodName: String?,
    /** Elegibilidad hoy, sin supuestos. */
    val eligibility: Eligibility,
    /** Período del plan: decide en qué parte del año se ofrece (#92). */
    val curricularPeriod: CurriculumPeriod? = null,
)

sealed interface PlanningState {
    data object NoActiveProgram : PlanningState
    data object NoCurriculum : PlanningState

    /**
     * [periods]: los «planificados» y los que conservan asignaturas planificadas aunque ya no lo
     * estén, en orden cronológico. [maxLoad]: carga máxima del programa.
     */
    data class Ready(
        val programId: String,
        val periods: List<PlannedPeriod>,
        val candidates: List<PlanCandidate>,
        val maxLoad: Int? = null,
        /** Asignaturas aprobadas, convalidadas o en curso hoy (valor `true` = en curso): no se planifican. */
        val registered: Map<String, Boolean> = emptyMap(),
        /** Estimación de graduación con lo planificado y la carga máxima (#36). */
        val estimate: GraduationEstimate,
    ) : PlanningState
}

/** Planifica varias asignaturas en un período futuro; omite las que no cumplen las reglas y dice por qué. */
class PlanSubjectsUseCase @Inject constructor(
    private val observePlanning: ObservePlanningUseCase,
    private val plannedRepository: PlannedCourseRepository,
    private val transactionRunner: TransactionRunner,
    private val idGenerator: IdGenerator,
    private val clock: Clock,
) {
    suspend operator fun invoke(programId: String, periodId: String, subjectIds: List<String>): PlanningResult<PlanResult> =
        transactionRunner.run {
            // La planificación evaluada es la única fuente de las reglas: lo que no ofrece, no se acepta.
            val state = observePlanning().first() as? PlanningState.Ready ?: return@run PlanningResult.NotFound
            if (state.programId != programId) return@run PlanningResult.NotFound
            val period = state.periods.firstOrNull { it.period.id == periodId }
            if (period == null || !period.acceptsNew) return@run PlanningResult.PeriodNotPlannable

            val offered = period.offered.map { it.subjectId }.toSet()
            val candidates = state.candidates.associateBy { it.subjectId }
            val planned = state.periods.flatMap { p -> p.entries.map { it.subjectId } }.toSet()
            // Cursar a la vez: sin su pareja elegida o ya planificada en el período, no se añade (y
            // quitarla puede dejar sin pareja a otra, por eso se repite).
            val inPeriod = period.entries.map { it.subjectId }.toSet()
            val chosen = subjectIds.distinct().filter { it in offered }.toMutableSet()
            do {
                val alone = chosen.filter { id -> period.offeredTogether[id].orEmpty().any { it.subjectId !in chosen && it.subjectId !in inPeriod } }
                chosen -= alone.toSet()
            } while (alone.isNotEmpty())
            val result = subjectIds.distinct().fold(PlanResult()) { acc, id ->
                val candidate = candidates[id]
                when {
                    id in chosen -> acc.copy(added = acc.added + id)
                    id in offered -> acc.copy(skippedTogether = acc.skippedTogether + id)
                    id in planned -> acc.copy(skippedAlreadyPlanned = acc.skippedAlreadyPlanned + id)
                    candidate == null -> acc.copy(skippedOther = acc.skippedOther + id)
                    OfferingRule.isOffered(candidate.curricularPeriod, period.period) == false ->
                        acc.copy(skippedNotOffered = acc.skippedNotOffered + id)
                    else -> acc.copy(skippedRequirements = acc.skippedRequirements + id)
                }
            }.let { acc ->
                // Las aprobadas, convalidadas o en curso no son candidatas: se distinguen para explicarlo.
                val approvedOrInProgress = acc.skippedOther.filter { it in state.registered }
                acc.copy(
                    skippedOther = acc.skippedOther - approvedOrInProgress.toSet(),
                    skippedApproved = approvedOrInProgress.filter { state.registered[it] != true },
                    skippedInProgress = approvedOrInProgress.filter { state.registered[it] == true },
                )
            }
            val now = clock.instant()
            plannedRepository.addAll(result.added.map { PlannedCourse(idGenerator.newId(), programId, periodId, it, now) })
            PlanningResult.Success(result)
        }
}

/** Quita una asignatura de la planificación. No toca el historial. */
class RemovePlannedCourseUseCase @Inject constructor(
    private val plannedRepository: PlannedCourseRepository,
) {
    suspend operator fun invoke(plannedCourseId: String): PlanningResult<Unit> =
        if (plannedRepository.remove(plannedCourseId)) PlanningResult.Success(Unit) else PlanningResult.NotFound
}

/** Cuántas asignaturas planificadas se quitarían al borrar un período. */
class CountPlannedInPeriodUseCase @Inject constructor(
    private val plannedRepository: PlannedCourseRepository,
) {
    suspend operator fun invoke(periodId: String): Int = plannedRepository.countInPeriod(periodId)
}

/** Carga máxima de asignaturas por período del programa (#35); `null` = sin límite. */
class SetMaxLoadUseCase @Inject constructor(
    private val programRepository: StudentProgramRepository,
    private val clock: Clock,
) {
    suspend operator fun invoke(programId: String, maxSubjects: Int?): PlanningResult<Unit> {
        if (maxSubjects != null && maxSubjects < 1) return PlanningResult.NotFound
        val program = programRepository.getProgram(programId) ?: return PlanningResult.NotFound
        val updated = program.copy(maxSubjectsPerPeriod = maxSubjects, updatedAt = clock.instant())
        return if (programRepository.updateProgram(updated)) PlanningResult.Success(Unit) else PlanningResult.NotFound
    }
}

/**
 * Planificación del **programa actual**. Cada período se evalúa con el motor de requisitos (#29)
 * suponiendo aprobado lo planificado en los períodos anteriores.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ObservePlanningUseCase @Inject constructor(
    private val observeEligibility: ObserveEligibilityUseCase,
    private val periodRepository: AcademicPeriodRepository,
    private val plannedRepository: PlannedCourseRepository,
) {
    operator fun invoke(): Flow<PlanningState> = observeEligibility().flatMapLatest { state ->
        when (state) {
            EligibilityState.NoActiveProgram -> flowOf(PlanningState.NoActiveProgram)
            EligibilityState.NoCurriculum -> flowOf(PlanningState.NoCurriculum)
            is EligibilityState.Ready -> {
                val programId = state.plan.program.id
                combine(periodRepository.observePeriods(programId), plannedRepository.observePlanned(programId)) { periods, planned ->
                    build(state, periods, planned)
                }
            }
        }
    }.distinctUntilChanged()

    private fun build(state: EligibilityState.Ready, periods: List<AcademicPeriod>, planned: List<PlannedCourse>): PlanningState.Ready {
        val placed = state.plan.sections.flatMap { section -> section.subjects.map { it to section.period } }
        val bySubject = placed.associateBy { it.first.subject.id }
        val nameByPlacement = placed.associate { it.first.placement.id to it.first.subject.name }
        val subjectByPlacement = placed.associate { it.first.placement.id to it.first.subject.id }
        val periodName = periods.associate { it.id to it.name }
        val periodIndex = periods.withIndex().associate { (i, p) -> p.id to i }
        val plannedPeriodBySubject = planned.associate { it.subjectId to it.academicPeriodId }

        // Hoy (sin supuestos): aprobadas, convalidadas o en curso no se planifican.
        val registered = placed.mapNotNull { (subject, _) ->
            when (state.byCurriculumSubject[subject.placement.id]?.eligibility) {
                Eligibility.APPROVED -> subject.subject.id to false
                Eligibility.IN_PROGRESS -> subject.subject.id to true
                else -> null
            }
        }.toMap()

        val candidates = placed.mapNotNull { (subject, curricularPeriod) ->
            val eligibility = state.byCurriculumSubject[subject.placement.id]?.eligibility ?: return@mapNotNull null
            if (subject.subject.id in plannedPeriodBySubject || subject.subject.id in registered) return@mapNotNull null
            PlanCandidate(subject.subject.id, subject.placement.id, subject.subject.name, curricularPeriod?.name, eligibility, curricularPeriod)
        }

        /**
         * Elegibilidad suponiendo aprobado lo planificado en períodos anteriores a [period]. Con
         * [together], cursar a la vez solo se cumple con lo planificado en el mismo período.
         */
        fun evaluationFor(period: AcademicPeriod, together: Set<String>? = null): Map<String, SubjectEligibility> {
            val index = periodIndex[period.id] ?: return state.byCurriculumSubject
            val assumed = planned.filter { (periodIndex[it.academicPeriodId] ?: Int.MAX_VALUE) < index }.map { it.subjectId }.toSet()
            return state.inputs?.evaluate(assumed, together) ?: state.byCurriculumSubject
        }

        val entriesByPeriod = planned.groupBy { it.academicPeriodId }
        val plannedPeriods = periods
            .filter { it.status == AcademicPeriodStatus.PLANNED || it.id in entriesByPeriod }
            .map { period ->
                val evaluation = evaluationFor(period)
                val inPeriod = entriesByPeriod[period.id].orEmpty()
                val plannedEvaluation = if (inPeriod.isEmpty()) evaluation else evaluationFor(period, together = inPeriod.map { it.subjectId }.toSet())
                val entries = inPeriod.map { course ->
                    val (placedSubject, curricular) = bySubject[course.subjectId] ?: (null to null)
                    val result = placedSubject?.let { plannedEvaluation[it.placement.id] }
                    PlannedEntry(
                        plannedCourseId = course.id,
                        subjectId = course.subjectId,
                        curriculumSubjectId = placedSubject?.placement?.id,
                        name = placedSubject?.subject?.name,
                        eligibility = result?.eligibility,
                        warnings = result?.missing.orEmpty().map { condition ->
                            val requiredSubject = subjectByPlacement[condition.requiredCurriculumSubjectId]
                            PlanWarning(
                                kind = condition.kind,
                                requiredName = nameByPlacement[condition.requiredCurriculumSubjectId].orEmpty(),
                                requiredStatus = condition.requiredStatus,
                                requiredInProgress = condition.requiredInProgress,
                                requiredPlannedIn = requiredSubject?.let(plannedPeriodBySubject::get)?.let(periodName::get),
                            )
                        },
                        notOffered = OfferingRule.isOffered(curricular, period) == false,
                        alreadyRegistered = course.subjectId in registered,
                    )
                }
                val offered = candidates.filter { candidate ->
                    evaluation[candidate.curriculumSubjectId]?.eligibility == Eligibility.AVAILABLE &&
                        OfferingRule.isOffered(candidate.curricularPeriod, period) != false
                }.toMutableList()
                // Una que debe llevarse a la vez con otra que no se ofrece aquí tampoco se ofrece.
                val inPeriodIds = inPeriod.map { it.subjectId }.toSet()
                do {
                    val ids = offered.map { it.subjectId }.toSet()
                    val unpaired = offered.filter { candidate ->
                        evaluation[candidate.curriculumSubjectId]?.togetherWith.orEmpty()
                            .any { placement -> subjectByPlacement[placement].let { it !in ids && it !in inPeriodIds } }
                    }
                    offered -= unpaired.toSet()
                } while (unpaired.isNotEmpty())
                PlannedPeriod(
                    period = period,
                    entries = entries,
                    offered = offered,
                    maxLoad = state.plan.program.maxSubjectsPerPeriod,
                    offeredTogether = offered.mapNotNull { candidate ->
                        val partners = evaluation[candidate.curriculumSubjectId]?.togetherWith.orEmpty().mapNotNull { placement ->
                            subjectByPlacement[placement]?.let { PlanPartner(it, nameByPlacement[placement].orEmpty()) }
                        }
                        partners.takeIf { it.isNotEmpty() }?.let { candidate.subjectId to it }
                    }.toMap(),
                )
            }
        val estimate = GraduationEstimator.estimate(
            subjects = placed.map { (subject, curricular) -> EstimatorSubject(subject.placement.id, subject.subject.id, subject.subject.name, curricular) },
            today = state.byCurriculumSubject,
            evaluate = { assumed -> state.inputs?.evaluate(assumed) ?: state.byCurriculumSubject },
            periods = periods,
            planned = plannedPeriods,
            maxLoad = state.plan.program.maxSubjectsPerPeriod,
        )
        return PlanningState.Ready(state.plan.program.id, plannedPeriods, candidates, state.plan.program.maxSubjectsPerPeriod, registered, estimate)
    }
}
