package com.uniflow.app.domain.usecase.curriculum

import com.uniflow.app.domain.common.IdGenerator
import com.uniflow.app.domain.model.CurriculumOrigin
import com.uniflow.app.domain.model.CurriculumSubject
import com.uniflow.app.domain.model.PlacedSubject
import com.uniflow.app.domain.model.Subject
import com.uniflow.app.domain.repository.CurriculumRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/**
 * Datos de una asignatura tal como los introduce el estudiante. Lo que no se conoce queda `null`;
 * no se inventan códigos ni créditos.
 */
data class SubjectInput(
    val name: String,
    val code: String? = null,
    val credits: Int? = null,
    val description: String? = null,
    val notes: String? = null,
)

private fun String?.cleaned(): String? = this?.trim()?.takeIf { it.isNotEmpty() }

private fun SubjectInput.basicErrors(): Set<CurriculumValidationError> = buildSet {
    if (name.isBlank()) add(CurriculumValidationError.SUBJECT_NAME_REQUIRED)
    if (credits != null && credits < 0) add(CurriculumValidationError.CREDITS_INVALID)
}

/**
 * Reglas de duplicados dentro de una versión (además de la unicidad de la base):
 * un código no se repite en la versión y un nombre no se repite en el mismo período.
 * Las asignaturas genéricas repetidas se nombran distinto ("Electiva I", "Electiva II").
 */
private fun duplicateErrors(
    existing: List<PlacedSubject>,
    input: SubjectInput,
    periodId: String?,
    ignoreCurriculumSubjectId: String? = null,
): Set<CurriculumValidationError> = buildSet {
    val others = existing.filter { it.placement.id != ignoreCurriculumSubjectId }
    val code = input.code.cleaned()
    if (code != null && others.any { it.subject.code.equals(code, ignoreCase = true) }) {
        add(CurriculumValidationError.SUBJECT_CODE_DUPLICATE)
    }
    val name = input.name.trim()
    if (others.any { it.placement.curriculumPeriodId == periodId && it.subject.name.equals(name, ignoreCase = true) }) {
        add(CurriculumValidationError.SUBJECT_DUPLICATE_IN_PERIOD)
    }
}

/** Comprueba que el período (si hay) pertenezca a la versión. */
private suspend fun CurriculumRepository.periodError(versionId: String, periodId: String?): CurriculumValidationError? {
    if (periodId == null) return null
    val period = getPeriod(periodId)
    return if (period?.curriculumVersionId == versionId) null else CurriculumValidationError.PERIOD_NOT_IN_VERSION
}

/**
 * Añade una asignatura nueva a una versión de un pensum personal, ubicada en un período
 * (o sin período) al final de él. La asignatura se crea como personal del mismo programa
 * propietario que el pensum, junto con su ubicación, en una sola transacción.
 */
class AddSubjectToCurriculumUseCase @Inject constructor(
    private val curriculumRepository: CurriculumRepository,
    private val idGenerator: IdGenerator,
) {
    suspend operator fun invoke(versionId: String, periodId: String?, input: SubjectInput): CurriculumResult<PlacedSubject> {
        input.basicErrors().takeIf { it.isNotEmpty() }?.let { return CurriculumResult.Invalid(it) }

        val version = curriculumRepository.getVersion(versionId) ?: return CurriculumResult.NotFound
        val curriculum = curriculumRepository.getCurriculum(version.curriculumId) ?: return CurriculumResult.NotFound
        if (curriculum.origin != CurriculumOrigin.CUSTOM) return CurriculumResult.NotEditable

        val errors = buildSet {
            curriculumRepository.periodError(versionId, periodId)?.let(::add)
            addAll(duplicateErrors(curriculumRepository.observePlacedSubjects(versionId).first(), input, periodId))
        }
        if (errors.isNotEmpty()) return CurriculumResult.Invalid(errors)

        val subject = Subject(
            id = idGenerator.newId(),
            origin = CurriculumOrigin.CUSTOM,
            ownerProgramId = curriculum.ownerProgramId,
            code = input.code.cleaned(),
            name = input.name.trim(),
            description = input.description.cleaned(),
            defaultCredits = input.credits,
        )
        val placement = curriculumRepository.addSubject(
            subject,
            CurriculumSubject(
                id = idGenerator.newId(),
                curriculumVersionId = versionId,
                subjectId = subject.id,
                curriculumPeriodId = periodId,
                displayOrder = 0, // Lo asigna el repositorio dentro de la transacción.
                credits = null,
                notes = input.notes.cleaned(),
            ),
        )
        return CurriculumResult.Success(PlacedSubject(placement, subject))
    }
}

/** Edita los datos de una asignatura de un pensum personal. No cambia su período ni su orden. */
class UpdateCurriculumSubjectUseCase @Inject constructor(
    private val curriculumRepository: CurriculumRepository,
) {
    suspend operator fun invoke(curriculumSubjectId: String, input: SubjectInput): CurriculumResult<PlacedSubject> {
        input.basicErrors().takeIf { it.isNotEmpty() }?.let { return CurriculumResult.Invalid(it) }

        val current = curriculumRepository.getPlacedSubject(curriculumSubjectId) ?: return CurriculumResult.NotFound
        val versionId = current.placement.curriculumVersionId
        curriculumRepository.editableVersionError(versionId)?.let { return it }
        if (current.subject.origin != CurriculumOrigin.CUSTOM) return CurriculumResult.NotEditable

        val duplicates = duplicateErrors(
            curriculumRepository.observePlacedSubjects(versionId).first(),
            input,
            current.placement.curriculumPeriodId,
            ignoreCurriculumSubjectId = curriculumSubjectId,
        )
        if (duplicates.isNotEmpty()) return CurriculumResult.Invalid(duplicates)

        val subject = current.subject.copy(
            code = input.code.cleaned(),
            name = input.name.trim(),
            description = input.description.cleaned(),
            defaultCredits = input.credits,
        )
        val placement = current.placement.copy(notes = input.notes.cleaned())
        if (!curriculumRepository.updatePlacedSubject(subject, placement)) return CurriculumResult.NotFound
        return CurriculumResult.Success(PlacedSubject(placement, subject))
    }
}

/**
 * Cambia el período curricular de una asignatura en un pensum personal (corrección del plan).
 * Es la única forma de cambiar ese período: cursar la asignatura en otro período real no lo modifica.
 */
class MoveCurriculumSubjectUseCase @Inject constructor(
    private val curriculumRepository: CurriculumRepository,
) {
    suspend operator fun invoke(curriculumSubjectId: String, periodId: String?): CurriculumResult<CurriculumSubject> {
        val current = curriculumRepository.getPlacedSubject(curriculumSubjectId) ?: return CurriculumResult.NotFound
        val versionId = current.placement.curriculumVersionId
        curriculumRepository.editableVersionError(versionId)?.let { return it }
        if (current.placement.curriculumPeriodId == periodId) return CurriculumResult.Success(current.placement)

        val errors = buildSet {
            curriculumRepository.periodError(versionId, periodId)?.let(::add)
            val sameNameThere = curriculumRepository.observePlacedSubjects(versionId).first().any {
                it.placement.id != curriculumSubjectId && it.placement.curriculumPeriodId == periodId &&
                    it.subject.name.equals(current.subject.name, ignoreCase = true)
            }
            if (sameNameThere) add(CurriculumValidationError.SUBJECT_DUPLICATE_IN_PERIOD)
        }
        if (errors.isNotEmpty()) return CurriculumResult.Invalid(errors)

        val moved = curriculumRepository.movePlacement(curriculumSubjectId, periodId) ?: return CurriculumResult.NotFound
        return CurriculumResult.Success(moved)
    }
}
