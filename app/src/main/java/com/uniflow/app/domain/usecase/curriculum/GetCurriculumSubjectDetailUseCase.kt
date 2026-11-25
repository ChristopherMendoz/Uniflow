package com.uniflow.app.domain.usecase.curriculum

import com.uniflow.app.domain.model.ActiveProgramState
import com.uniflow.app.domain.model.CurriculumPeriod
import com.uniflow.app.domain.model.PlacedSubject
import com.uniflow.app.domain.model.RequirementKind
import com.uniflow.app.domain.repository.CurriculumRepository
import com.uniflow.app.domain.repository.RequirementRepository
import com.uniflow.app.domain.repository.StudentCurriculumRepository
import com.uniflow.app.domain.usecase.program.ObserveActiveProgramUseCase
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/** Condición con el nombre de la asignatura requerida, lista para mostrar. */
data class ResolvedCondition(
    val kind: RequirementKind,
    val requiredCurriculumSubjectId: String,
    val requiredName: String,
)

data class CurriculumSubjectDetail(
    /** Programa actual al que pertenece el plan; su historial académico se consulta con él. */
    val programId: String,
    val subject: PlacedSubject,
    val period: CurriculumPeriod?,
    /** Alternativas (OR); cada una exige todas sus condiciones (AND). */
    val requirementAlternatives: List<List<ResolvedCondition>>,
    /** Nombres de las asignaturas que cuentan como esta. */
    val equivalentNames: List<String>,
)

/**
 * Detalle de una asignatura del plan del **programa actual**. Devuelve `null` si la asignatura no
 * existe o no pertenece al pensum activo de ese programa, para no mostrar datos de otro.
 */
class GetCurriculumSubjectDetailUseCase @Inject constructor(
    private val observeActiveProgram: ObserveActiveProgramUseCase,
    private val studentCurriculumRepository: StudentCurriculumRepository,
    private val curriculumRepository: CurriculumRepository,
    private val requirementRepository: RequirementRepository,
) {
    suspend operator fun invoke(curriculumSubjectId: String): CurriculumSubjectDetail? {
        val program = (observeActiveProgram().first() as? ActiveProgramState.Selected)?.program ?: return null
        val activeVersionId = studentCurriculumRepository.getActive(program.id)?.curriculumVersionId ?: return null
        val placed = curriculumRepository.getPlacedSubject(curriculumSubjectId) ?: return null
        if (placed.placement.curriculumVersionId != activeVersionId) return null

        val subjectsById = curriculumRepository.observePlacedSubjects(activeVersionId).first().associateBy { it.placement.id }
        val alternatives = requirementRepository.observeGroups(activeVersionId).first()
            .filter { it.targetCurriculumSubjectId == curriculumSubjectId }
            .sortedBy { it.displayOrder }
            .map { group ->
                group.conditions.map { condition ->
                    ResolvedCondition(
                        kind = condition.kind,
                        requiredCurriculumSubjectId = condition.requiredCurriculumSubjectId,
                        requiredName = subjectsById[condition.requiredCurriculumSubjectId]?.subject?.name.orEmpty(),
                    )
                }.sortedWith(compareBy({ it.kind }, { it.requiredName }))
            }
        val equivalents = requirementRepository.observeEquivalences(curriculumSubjectId).first().mapNotNull { equivalence ->
            (subjectsById[equivalence.equivalentCurriculumSubjectId]
                ?: curriculumRepository.getPlacedSubject(equivalence.equivalentCurriculumSubjectId))?.subject?.name
        }
        return CurriculumSubjectDetail(
            programId = program.id,
            subject = placed,
            period = placed.placement.curriculumPeriodId?.let { curriculumRepository.getPeriod(it) },
            requirementAlternatives = alternatives,
            equivalentNames = equivalents.sorted(),
        )
    }
}
