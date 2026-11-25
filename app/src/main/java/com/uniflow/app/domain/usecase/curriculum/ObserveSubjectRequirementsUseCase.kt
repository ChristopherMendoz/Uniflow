package com.uniflow.app.domain.usecase.curriculum

import com.uniflow.app.domain.model.CurriculumOrigin
import com.uniflow.app.domain.model.PlacedSubject
import com.uniflow.app.domain.model.RequirementGroup
import com.uniflow.app.domain.model.SubjectEquivalence
import com.uniflow.app.domain.repository.RequirementRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/** Requisitos y equivalencias de una asignatura, con las demás asignaturas de su versión para elegir. */
data class SubjectRequirements(
    val target: PlacedSubject,
    /** Las demás asignaturas de la versión, en el orden del plan. */
    val candidates: List<PlacedSubject>,
    /** Alternativas (OR) en su orden. */
    val groups: List<RequirementGroup>,
    val equivalences: List<SubjectEquivalence>,
    val isEditable: Boolean,
) {
    private val byId: Map<String, PlacedSubject> = (candidates + target).associateBy { it.placement.id }

    fun nameOf(curriculumSubjectId: String): String? = byId[curriculumSubjectId]?.subject?.name
}

/**
 * Requisitos de una asignatura del plan del **programa actual**. Emite `null` si la asignatura no
 * pertenece a ese plan (p. ej. tras cambiar de programa o eliminarla).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ObserveSubjectRequirementsUseCase @Inject constructor(
    private val observePlan: ObserveCurriculumPlanUseCase,
    private val requirementRepository: RequirementRepository,
) {
    operator fun invoke(curriculumSubjectId: String): Flow<SubjectRequirements?> =
        observePlan().flatMapLatest { state ->
            val plan = (state as? CurriculumPlanState.Ready)?.plan ?: return@flatMapLatest flowOf(null)
            val all = plan.sections.flatMap { it.subjects }
            val target = all.firstOrNull { it.placement.id == curriculumSubjectId } ?: return@flatMapLatest flowOf(null)
            requirementRepository.observeEquivalences(curriculumSubjectId).map { equivalences ->
                SubjectRequirements(
                    target = target,
                    candidates = all.filter { it.placement.id != curriculumSubjectId },
                    groups = plan.requirementsBySubject[curriculumSubjectId].orEmpty().sortedBy { it.displayOrder },
                    equivalences = equivalences,
                    isEditable = plan.curriculum.origin == CurriculumOrigin.CUSTOM,
                )
            }
        }
}
