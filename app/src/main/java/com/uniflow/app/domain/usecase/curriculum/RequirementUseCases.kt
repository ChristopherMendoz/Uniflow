package com.uniflow.app.domain.usecase.curriculum

import com.uniflow.app.domain.common.IdGenerator
import com.uniflow.app.domain.model.RequirementCondition
import com.uniflow.app.domain.model.RequirementGroup
import com.uniflow.app.domain.model.SubjectEquivalence
import com.uniflow.app.domain.repository.CurriculumRepository
import com.uniflow.app.domain.repository.RequirementRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject

sealed interface RequirementResult<out T> {
    /** Guardado; [warnings] son avisos que no impiden guardar. */
    data class Success<T>(val value: T, val warnings: List<RequirementWarning> = emptyList()) : RequirementResult<T>
    data class Invalid(val errors: List<RequirementError>) : RequirementResult<Nothing>
    data object NotFound : RequirementResult<Nothing>

    /** Pertenece a un pensum del catálogo: no se modifica. */
    data object NotEditable : RequirementResult<Nothing>
}

private fun CurriculumResult<Nothing>.toRequirementResult(): RequirementResult<Nothing> = when (this) {
    CurriculumResult.NotEditable -> RequirementResult.NotEditable
    else -> RequirementResult.NotFound
}

/** Reúne lo que el validador necesita de la versión de la asignatura objetivo. */
private class VersionContext(
    private val curriculumRepository: CurriculumRepository,
    private val requirementRepository: RequirementRepository,
) {
    suspend fun versionOf(curriculumSubjectId: String): String? =
        curriculumRepository.getPlacedSubject(curriculumSubjectId)?.placement?.curriculumVersionId

    suspend fun validate(
        versionId: String,
        targetId: String,
        conditions: List<ConditionInput>,
        excludeGroupId: String?,
    ): RequirementValidation = RequirementValidator.validate(
        targetCurriculumSubjectId = targetId,
        conditions = conditions,
        subjects = curriculumRepository.observePlacedSubjects(versionId).first(),
        periods = curriculumRepository.observePeriods(versionId).first(),
        otherGroups = requirementRepository.observeGroups(versionId).first().filter { it.id != excludeGroupId },
    )
}

/**
 * Añade una alternativa de requisitos (grupo AND) a una asignatura de un pensum personal.
 * Las alternativas de una misma asignatura se combinan con OR.
 */
class AddRequirementGroupUseCase @Inject constructor(
    private val curriculumRepository: CurriculumRepository,
    private val requirementRepository: RequirementRepository,
    private val idGenerator: IdGenerator,
) {
    suspend operator fun invoke(
        targetCurriculumSubjectId: String,
        conditions: List<ConditionInput>,
    ): RequirementResult<RequirementGroup> {
        val context = VersionContext(curriculumRepository, requirementRepository)
        val versionId = context.versionOf(targetCurriculumSubjectId) ?: return RequirementResult.NotFound
        curriculumRepository.editableVersionError(versionId)?.let { return it.toRequirementResult() }

        val validation = context.validate(versionId, targetCurriculumSubjectId, conditions, excludeGroupId = null)
        if (!validation.isValid) return RequirementResult.Invalid(validation.errors)

        val groupId = idGenerator.newId()
        val group = requirementRepository.createGroup(
            RequirementGroup(
                id = groupId,
                targetCurriculumSubjectId = targetCurriculumSubjectId,
                displayOrder = 0, // Lo asigna el repositorio dentro de la transacción.
                conditions = conditions.map {
                    RequirementCondition(idGenerator.newId(), groupId, it.kind, it.requiredCurriculumSubjectId)
                },
            ),
        )
        return RequirementResult.Success(group, validation.warnings)
    }
}

/** Sustituye las condiciones de una alternativa existente (validando de nuevo ciclos y referencias). */
class UpdateRequirementGroupUseCase @Inject constructor(
    private val curriculumRepository: CurriculumRepository,
    private val requirementRepository: RequirementRepository,
    private val idGenerator: IdGenerator,
) {
    suspend operator fun invoke(groupId: String, conditions: List<ConditionInput>): RequirementResult<RequirementGroup> {
        val current = requirementRepository.getGroup(groupId) ?: return RequirementResult.NotFound
        val context = VersionContext(curriculumRepository, requirementRepository)
        val versionId = context.versionOf(current.targetCurriculumSubjectId) ?: return RequirementResult.NotFound
        curriculumRepository.editableVersionError(versionId)?.let { return it.toRequirementResult() }

        val validation = context.validate(versionId, current.targetCurriculumSubjectId, conditions, excludeGroupId = groupId)
        if (!validation.isValid) return RequirementResult.Invalid(validation.errors)

        val newConditions = conditions.map {
            RequirementCondition(idGenerator.newId(), groupId, it.kind, it.requiredCurriculumSubjectId)
        }
        requirementRepository.replaceConditions(groupId, newConditions)
        return RequirementResult.Success(current.copy(conditions = newConditions), validation.warnings)
    }
}

/** Elimina una alternativa de requisitos con sus condiciones. */
class DeleteRequirementGroupUseCase @Inject constructor(
    private val curriculumRepository: CurriculumRepository,
    private val requirementRepository: RequirementRepository,
) {
    suspend operator fun invoke(groupId: String): RequirementResult<Unit> {
        val group = requirementRepository.getGroup(groupId) ?: return RequirementResult.NotFound
        val versionId = curriculumRepository.getPlacedSubject(group.targetCurriculumSubjectId)
            ?.placement?.curriculumVersionId ?: return RequirementResult.NotFound
        curriculumRepository.editableVersionError(versionId)?.let { return it.toRequirementResult() }
        return if (requirementRepository.deleteGroup(groupId)) RequirementResult.Success(Unit) else RequirementResult.NotFound
    }
}

/**
 * Declara que [equivalentCurriculumSubjectId] (de esta u otra versión) satisface la asignatura de
 * un pensum personal. Sirve para cambiar de versión sin perder el progreso (#17).
 */
class AddSubjectEquivalenceUseCase @Inject constructor(
    private val curriculumRepository: CurriculumRepository,
    private val requirementRepository: RequirementRepository,
    private val idGenerator: IdGenerator,
) {
    suspend operator fun invoke(
        curriculumSubjectId: String,
        equivalentCurriculumSubjectId: String,
        notes: String? = null,
    ): RequirementResult<SubjectEquivalence> {
        if (curriculumSubjectId == equivalentCurriculumSubjectId) {
            return RequirementResult.Invalid(listOf(RequirementError.SelfReference))
        }
        val target = curriculumRepository.getPlacedSubject(curriculumSubjectId) ?: return RequirementResult.NotFound
        if (curriculumRepository.getPlacedSubject(equivalentCurriculumSubjectId) == null) {
            return RequirementResult.Invalid(listOf(RequirementError.NotInVersion(setOf(equivalentCurriculumSubjectId))))
        }
        curriculumRepository.editableVersionError(target.placement.curriculumVersionId)?.let { return it.toRequirementResult() }

        val existing = requirementRepository.observeEquivalences(curriculumSubjectId).first()
        if (existing.any { it.equivalentCurriculumSubjectId == equivalentCurriculumSubjectId }) {
            return RequirementResult.Invalid(listOf(RequirementError.DuplicateCondition(equivalentCurriculumSubjectId)))
        }
        val equivalence = SubjectEquivalence(
            id = idGenerator.newId(),
            curriculumSubjectId = curriculumSubjectId,
            equivalentCurriculumSubjectId = equivalentCurriculumSubjectId,
            notes = notes?.trim()?.takeIf { it.isNotEmpty() },
        )
        requirementRepository.createEquivalence(equivalence)
        return RequirementResult.Success(equivalence)
    }
}

class RemoveSubjectEquivalenceUseCase @Inject constructor(
    private val curriculumRepository: CurriculumRepository,
    private val requirementRepository: RequirementRepository,
) {
    suspend operator fun invoke(equivalenceId: String): RequirementResult<Unit> {
        val equivalence = requirementRepository.getEquivalence(equivalenceId) ?: return RequirementResult.NotFound
        val versionId = curriculumRepository.getPlacedSubject(equivalence.curriculumSubjectId)
            ?.placement?.curriculumVersionId ?: return RequirementResult.NotFound
        curriculumRepository.editableVersionError(versionId)?.let { return it.toRequirementResult() }
        return if (requirementRepository.deleteEquivalence(equivalenceId)) RequirementResult.Success(Unit) else RequirementResult.NotFound
    }
}
