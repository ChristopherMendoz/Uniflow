package com.uniflow.app.domain.usecase.eligibility

import com.uniflow.app.domain.academicengine.EligibilityEngine
import com.uniflow.app.domain.model.AcademicHistory
import com.uniflow.app.domain.academicengine.PlanEntry
import com.uniflow.app.domain.academicengine.SubjectEligibility
import com.uniflow.app.domain.repository.AcademicRecordRepository
import com.uniflow.app.domain.repository.RequirementRepository
import com.uniflow.app.domain.usecase.curriculum.CurriculumPlan
import com.uniflow.app.domain.usecase.curriculum.CurriculumPlanState
import com.uniflow.app.domain.usecase.curriculum.ObserveCurriculumPlanUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject

sealed interface EligibilityState {
    data object NoActiveProgram : EligibilityState
    data object NoCurriculum : EligibilityState

    /**
     * [byCurriculumSubject]: elegibilidad de cada asignatura del plan, por ID de ubicación.
     * [inputs]: datos con que se evaluó, para reevaluar con supuestos (planificación, #35).
     */
    data class Ready(
        val plan: CurriculumPlan,
        val byCurriculumSubject: Map<String, SubjectEligibility>,
        val inputs: EligibilityInputs? = null,
    ) : EligibilityState
}

/** Entradas del motor, ya cargadas. [evaluate] admite supuestos sin consultar de nuevo la base. */
data class EligibilityInputs(
    val entries: List<PlanEntry>,
    val equivalents: Map<String, List<String>>,
    val histories: Map<String, AcademicHistory>,
    val plan: CurriculumPlan,
) {
    /** [together]: asignaturas llevadas en el mismo período (ver [EligibilityEngine.evaluate]). */
    fun evaluate(assumedApproved: Set<String> = emptySet(), together: Set<String>? = null): Map<String, SubjectEligibility> = EligibilityEngine.evaluate(
        entries = entries,
        groups = plan.requirementsBySubject,
        equivalentSubjects = equivalents,
        histories = histories,
        transferredSubjects = plan.transferredSubjects,
        assumedApproved = assumedApproved,
        together = together,
    )
}

/**
 * Elegibilidad de las asignaturas del plan del **programa actual** según sus requisitos y el
 * historial. Se recalcula al registrar intentos, editar requisitos o cambiar de programa.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ObserveEligibilityUseCase @Inject constructor(
    private val observePlan: ObserveCurriculumPlanUseCase,
    private val recordRepository: AcademicRecordRepository,
    private val requirementRepository: RequirementRepository,
) {
    operator fun invoke(): Flow<EligibilityState> = observePlan().flatMapLatest { state ->
        when (state) {
            CurriculumPlanState.NoActiveProgram -> flowOf(EligibilityState.NoActiveProgram)
            is CurriculumPlanState.NoCurriculum -> flowOf(EligibilityState.NoCurriculum)
            is CurriculumPlanState.Ready -> {
                val plan = state.plan
                combine(
                    recordRepository.observeHistories(plan.program.id),
                    requirementRepository.observeEquivalentSubjects(plan.version.id),
                ) { histories, equivalents ->
                    val inputs = EligibilityInputs(
                        entries = plan.sections.flatMap { it.subjects }.map { PlanEntry(it.placement.id, it.subject.id) },
                        equivalents = equivalents,
                        histories = histories.associateBy { it.record.subjectId },
                        plan = plan,
                    )
                    EligibilityState.Ready(plan, inputs.evaluate(), inputs)
                }
            }
        }
    }.distinctUntilChanged()
}
