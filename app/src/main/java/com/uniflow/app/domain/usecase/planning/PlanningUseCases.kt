package com.uniflow.app.domain.usecase.planning

import com.uniflow.app.domain.academicengine.Eligibility
import com.uniflow.app.domain.common.IdGenerator
import com.uniflow.app.domain.common.TransactionRunner
import com.uniflow.app.domain.model.AcademicPeriod
import com.uniflow.app.domain.model.AcademicPeriodStatus
import com.uniflow.app.domain.model.AttemptStatus
import com.uniflow.app.domain.model.CurriculumOrigin
import com.uniflow.app.domain.model.CurriculumPeriod
import com.uniflow.app.domain.model.OfferingRule
import com.uniflow.app.domain.model.PlannedCourse
import com.uniflow.app.domain.model.RequirementKind
import com.uniflow.app.domain.repository.AcademicPeriodRepository
import com.uniflow.app.domain.repository.AcademicRecordRepository
import com.uniflow.app.domain.repository.CreditTransferRepository
import com.uniflow.app.domain.repository.CurriculumRepository
import com.uniflow.app.domain.repository.PlannedCourseRepository
import com.uniflow.app.domain.repository.StudentCurriculumRepository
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
 * - Una asignatura se planifica una vez por programa; no se planifican las aprobadas ni las en curso.
 * - Las bloqueadas se pueden planificar: se advierte qué requisito falta y si está planificado antes.
 * - Planificar nunca crea intentos ni modifica el historial.
 * - Solo se planifica una asignatura en un período de la parte del año que le corresponde (#92).
 */

/** Resultado de planificar varias asignaturas, por ID de asignatura. */
data class PlanResult(
    val added: List<String> = emptyList(),
    val skippedApproved: List<String> = emptyList(),
    val skippedInProgress: List<String> = emptyList(),
    val skippedAlreadyPlanned: List<String> = emptyList(),
    /** No se ofrecen en la parte del año del período (#92). */
    val skippedNotOffered: List<String> = emptyList(),
    /** No existen o son personales de otro programa. */
    val skippedOther: List<String> = emptyList(),
)

sealed interface PlanningResult<out T> {
    data class Success<T>(val value: T) : PlanningResult<T>

    /** El período no existe, es de otro programa o no está «planificado». */
    data object PeriodNotPlannable : PlanningResult<Nothing>
    data object NotFound : PlanningResult<Nothing>
}

/** Planifica varias asignaturas en un período futuro, omitiendo las que no proceden. */
class PlanSubjectsUseCase @Inject constructor(
    private val periodRepository: AcademicPeriodRepository,
    private val curriculumRepository: CurriculumRepository,
    private val studentCurriculumRepository: StudentCurriculumRepository,
    private val recordRepository: AcademicRecordRepository,
    private val plannedRepository: PlannedCourseRepository,
    private val transferRepository: CreditTransferRepository,
    private val transactionRunner: TransactionRunner,
    private val idGenerator: IdGenerator,
    private val clock: Clock,
) {
    suspend operator fun invoke(programId: String, periodId: String, subjectIds: List<String>): PlanningResult<PlanResult> =
        transactionRunner.run {
            val period = periodRepository.getPeriod(periodId)
            if (period == null || period.studentProgramId != programId || period.status != AcademicPeriodStatus.PLANNED) {
                return@run PlanningResult.PeriodNotPlannable
            }
            val planned = plannedRepository.getPlanned(programId).map { it.subjectId }.toSet()
            // Período del plan actual de cada asignatura, para la regla de oferta.
            val versionId = studentCurriculumRepository.getActive(programId)?.curriculumVersionId
            val placements = versionId?.let { curriculumRepository.observePlacedSubjects(it).first() }.orEmpty()
            val curricularPeriodOf = placements.associate { it.subject.id to it.placement.curriculumPeriodId }
            val periodsById = mutableMapOf<String, CurriculumPeriod?>()
            suspend fun curricularPeriod(subjectId: String): CurriculumPeriod? =
                curricularPeriodOf[subjectId]?.let { id -> periodsById.getOrPut(id) { curriculumRepository.getPeriod(id) } }
            val notOffered = mutableListOf<String>()
            val added = mutableListOf<String>()
            val approved = mutableListOf<String>()
            val inProgress = mutableListOf<String>()
            val alreadyPlanned = mutableListOf<String>()
            val other = mutableListOf<String>()
            for (subjectId in subjectIds.distinct()) {
                val subject = curriculumRepository.getSubject(subjectId)
                if (subject == null || (subject.origin == CurriculumOrigin.CUSTOM && subject.ownerProgramId != programId)) {
                    other += subjectId
                    continue
                }
                val attempts = recordRepository.getHistory(programId, subjectId)?.attempts.orEmpty()
                when {
                    subjectId in planned -> alreadyPlanned += subjectId
                    attempts.any { it.status.isApproved } || transferRepository.getTransfer(programId, subjectId) != null -> approved += subjectId
                    attempts.any { it.status == AttemptStatus.IN_PROGRESS } -> inProgress += subjectId
                    OfferingRule.isOffered(curricularPeriod(subjectId), period) == false -> notOffered += subjectId
                    else -> added += subjectId
                }
            }
            val now = clock.instant()
            plannedRepository.addAll(added.map { PlannedCourse(idGenerator.newId(), programId, periodId, it, now) })
            PlanningResult.Success(PlanResult(added, approved, inProgress, alreadyPlanned, notOffered, other))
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

/** Requisito que falta a una asignatura planificada, y si está planificado en otro período. */
data class PlanWarning(
    val kind: RequirementKind,
    val requiredName: String,
    val requiredStatus: AttemptStatus?,
    val requiredInProgress: Boolean,
    /** Período en que está planificada la requerida; `null` si no lo está. */
    val requiredPlannedIn: String?,
    /** La requerida está planificada en un período **anterior**: probablemente se cumplirá. */
    val requiredPlannedEarlier: Boolean,
)

data class PlannedEntry(
    val plannedCourseId: String,
    val subjectId: String,
    /** `null` si la asignatura ya no está en el plan actual (p. ej. tras cambiar de versión). */
    val curriculumSubjectId: String?,
    val name: String?,
    /** Elegibilidad hoy; `null` si no está en el plan. */
    val eligibility: Eligibility?,
    val warnings: List<PlanWarning>,
    /** No se ofrece en la parte del año del período (p. ej. se planificó antes de indicarla). */
    val notOffered: Boolean = false,
)

/**
 * [offered]: candidatas que se pueden añadir a este período según la regla de oferta (#92).
 */
data class PlannedPeriod(val period: AcademicPeriod, val entries: List<PlannedEntry>, val offered: List<PlanCandidate> = emptyList()) {
    /** Solo se añaden asignaturas a períodos «planificados». */
    val acceptsNew: Boolean get() = period.status == AcademicPeriodStatus.PLANNED
}

/** Asignatura que se puede planificar: del plan, sin aprobar, sin intento en curso y sin planificar. */
data class PlanCandidate(
    val subjectId: String,
    val curriculumSubjectId: String,
    val name: String,
    /** Período curricular del plan, para orientarse. */
    val curricularPeriodName: String?,
    val eligibility: Eligibility,
    /** Período del plan: decide en qué parte del año se ofrece (#92). */
    val curricularPeriod: CurriculumPeriod? = null,
)

sealed interface PlanningState {
    data object NoActiveProgram : PlanningState
    data object NoCurriculum : PlanningState

    /**
     * [periods]: los «planificados» y los que conservan asignaturas planificadas aunque ya no lo
     * estén, en orden cronológico. [candidates]: en el orden del plan.
     */
    data class Ready(val programId: String, val periods: List<PlannedPeriod>, val candidates: List<PlanCandidate>) : PlanningState
}

/** Planificación del **programa actual**, con las advertencias del motor de requisitos (#29). */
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
        val periodIndex = periods.withIndex().associate { (i, p) -> p.id to i }
        val periodName = periods.associate { it.id to it.name }
        val plannedPeriodBySubject = planned.associate { it.subjectId to it.academicPeriodId }

        fun entry(course: PlannedCourse): PlannedEntry {
            val placedSubject = bySubject[course.subjectId]?.first
            val result = placedSubject?.let { state.byCurriculumSubject[it.placement.id] }
            val warnings = result?.missing.orEmpty().map { condition ->
                val requiredPeriod = subjectByPlacement[condition.requiredCurriculumSubjectId]?.let(plannedPeriodBySubject::get)
                PlanWarning(
                    kind = condition.kind,
                    requiredName = nameByPlacement[condition.requiredCurriculumSubjectId].orEmpty(),
                    requiredStatus = condition.requiredStatus,
                    requiredInProgress = condition.requiredInProgress,
                    requiredPlannedIn = requiredPeriod?.let(periodName::get),
                    requiredPlannedEarlier = requiredPeriod != null &&
                        (periodIndex[requiredPeriod] ?: Int.MAX_VALUE) < (periodIndex[course.academicPeriodId] ?: Int.MIN_VALUE),
                )
            }
            val curricular = bySubject[course.subjectId]?.second
            val period = periods.firstOrNull { it.id == course.academicPeriodId }
            val notOffered = period != null && OfferingRule.isOffered(curricular, period) == false
            return PlannedEntry(course.id, course.subjectId, placedSubject?.placement?.id, placedSubject?.subject?.name, result?.eligibility, warnings, notOffered)
        }

        val candidates = placed.mapNotNull { (subject, curricularPeriod) ->
            val eligibility = state.byCurriculumSubject[subject.placement.id]?.eligibility ?: return@mapNotNull null
            if (subject.subject.id in plannedPeriodBySubject) return@mapNotNull null
            if (eligibility != Eligibility.AVAILABLE && eligibility != Eligibility.BLOCKED) return@mapNotNull null
            PlanCandidate(subject.subject.id, subject.placement.id, subject.subject.name, curricularPeriod?.name, eligibility, curricularPeriod)
        }

        val entriesByPeriod = planned.groupBy { it.academicPeriodId }
        val plannedPeriods = periods
            .filter { it.status == AcademicPeriodStatus.PLANNED || it.id in entriesByPeriod }
            .map { period ->
                PlannedPeriod(
                    period = period,
                    entries = entriesByPeriod[period.id].orEmpty().map(::entry),
                    offered = candidates.filter { OfferingRule.isOffered(it.curricularPeriod, period) != false },
                )
            }
        return PlanningState.Ready(state.plan.program.id, plannedPeriods, candidates)
    }
}
