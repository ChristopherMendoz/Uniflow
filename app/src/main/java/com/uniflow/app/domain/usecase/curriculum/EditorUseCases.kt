package com.uniflow.app.domain.usecase.curriculum

import com.uniflow.app.domain.common.DeleteOutcome
import com.uniflow.app.domain.common.TransactionRunner
import com.uniflow.app.domain.repository.CurriculumRepository
import com.uniflow.app.domain.repository.RequirementRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/** Reordena todos los períodos de una versión de un pensum personal. */
class ReorderCurriculumPeriodsUseCase @Inject constructor(
    private val curriculumRepository: CurriculumRepository,
) {
    suspend operator fun invoke(versionId: String, orderedPeriodIds: List<String>): CurriculumResult<Unit> {
        curriculumRepository.editableVersionError(versionId)?.let { return it }
        val current = curriculumRepository.observePeriods(versionId).first().map { it.id }
        if (orderedPeriodIds.size != current.size || orderedPeriodIds.toSet() != current.toSet()) {
            return CurriculumResult.Invalid(setOf(CurriculumValidationError.ORDER_MISMATCH))
        }
        if (orderedPeriodIds != current) curriculumRepository.reorderPeriods(versionId, orderedPeriodIds)
        return CurriculumResult.Success(Unit)
    }
}

/**
 * Elimina un período vacío de un pensum personal. Si tiene asignaturas se bloquea: el estudiante
 * debe moverlas o eliminarlas antes, para no perderlas por accidente.
 */
class DeleteCurriculumPeriodUseCase @Inject constructor(
    private val curriculumRepository: CurriculumRepository,
) {
    suspend operator fun invoke(periodId: String): CurriculumResult<Unit> {
        val period = curriculumRepository.getPeriod(periodId) ?: return CurriculumResult.NotFound
        curriculumRepository.editableVersionError(period.curriculumVersionId)?.let { return it }

        val subjects = curriculumRepository.observePlacedSubjects(period.curriculumVersionId).first()
            .filter { it.placement.curriculumPeriodId == periodId }
        if (subjects.isNotEmpty()) {
            return CurriculumResult.Blocked(BlockReason.PERIOD_HAS_SUBJECTS, subjects.map { it.subject.name })
        }
        return when (curriculumRepository.deletePeriod(periodId)) {
            DeleteOutcome.DELETED -> CurriculumResult.Success(Unit)
            DeleteOutcome.NOT_FOUND -> CurriculumResult.NotFound
            DeleteOutcome.BLOCKED -> CurriculumResult.Blocked(BlockReason.HAS_DEPENDENT_DATA)
        }
    }
}

/** Reordena las asignaturas de un período (o las sin período) de un pensum personal. */
class ReorderCurriculumSubjectsUseCase @Inject constructor(
    private val curriculumRepository: CurriculumRepository,
) {
    suspend operator fun invoke(versionId: String, periodId: String?, orderedIds: List<String>): CurriculumResult<Unit> {
        curriculumRepository.editableVersionError(versionId)?.let { return it }
        val current = curriculumRepository.observePlacedSubjects(versionId).first()
            .filter { it.placement.curriculumPeriodId == periodId }
            .map { it.placement.id }
        if (orderedIds.size != current.size || orderedIds.toSet() != current.toSet()) {
            return CurriculumResult.Invalid(setOf(CurriculumValidationError.ORDER_MISMATCH))
        }
        if (orderedIds != current) curriculumRepository.reorderSubjects(orderedIds)
        return CurriculumResult.Success(Unit)
    }
}

/**
 * Elimina una asignatura de un pensum personal, junto con sus propios requisitos y equivalencias.
 *
 * - Se bloquea si es requisito de otras asignaturas (se indican cuáles): primero hay que quitar
 *   esos requisitos, para no dejar reglas incompletas sin que el estudiante lo decida.
 * - Si la base de datos rechaza el borrado por otros datos que dependen de ella (el historial
 *   académico de M4 usará RESTRICT), se informa como bloqueo; nunca se borra historial.
 * La confirmación previa la pide la interfaz.
 */
class DeleteCurriculumSubjectUseCase @Inject constructor(
    private val curriculumRepository: CurriculumRepository,
    private val requirementRepository: RequirementRepository,
) {
    suspend operator fun invoke(curriculumSubjectId: String): CurriculumResult<Unit> {
        val placed = curriculumRepository.getPlacedSubject(curriculumSubjectId) ?: return CurriculumResult.NotFound
        curriculumRepository.editableVersionError(placed.placement.curriculumVersionId)?.let { return it }

        val requiredBy = requirementRepository.requiredByNames(curriculumSubjectId)
        if (requiredBy.isNotEmpty()) return CurriculumResult.Blocked(BlockReason.SUBJECT_IS_REQUIRED, requiredBy.sorted())

        return when (curriculumRepository.deletePlacedSubject(curriculumSubjectId)) {
            DeleteOutcome.DELETED -> CurriculumResult.Success(Unit)
            DeleteOutcome.NOT_FOUND -> CurriculumResult.NotFound
            DeleteOutcome.BLOCKED -> CurriculumResult.Blocked(BlockReason.HAS_DEPENDENT_DATA)
        }
    }
}

/**
 * Guarda la edición de una asignatura: sus datos y, si cambió, su período curricular, en una sola
 * transacción. Si el cambio de período no es válido, tampoco se guardan los datos editados.
 */
class SaveCurriculumSubjectEditUseCase @Inject constructor(
    private val updateSubject: UpdateCurriculumSubjectUseCase,
    private val moveSubject: MoveCurriculumSubjectUseCase,
    private val transactionRunner: TransactionRunner,
) {
    suspend operator fun invoke(curriculumSubjectId: String, input: SubjectInput, periodId: String?): CurriculumResult<Unit> = try {
        transactionRunner.run {
            when (val updated = updateSubject(curriculumSubjectId, input)) {
                is CurriculumResult.Success -> {
                    if (updated.value.placement.curriculumPeriodId == periodId) {
                        CurriculumResult.Success(Unit)
                    } else {
                        when (val moved = moveSubject(curriculumSubjectId, periodId)) {
                            is CurriculumResult.Success -> CurriculumResult.Success(Unit)
                            is CurriculumResult.Invalid -> throw Rollback(moved)
                            CurriculumResult.NotFound -> throw Rollback(CurriculumResult.NotFound)
                            CurriculumResult.NotEditable -> throw Rollback(CurriculumResult.NotEditable)
                            is CurriculumResult.Blocked -> throw Rollback(moved)
                        }
                    }
                }
                is CurriculumResult.Invalid -> updated
                CurriculumResult.NotFound -> CurriculumResult.NotFound
                CurriculumResult.NotEditable -> CurriculumResult.NotEditable
                is CurriculumResult.Blocked -> updated
            }
        }
    } catch (e: Rollback) {
        e.result
    }

    /** Revierte la transacción y devuelve el resultado que la causó. */
    private class Rollback(val result: CurriculumResult<Nothing>) : RuntimeException()
}
