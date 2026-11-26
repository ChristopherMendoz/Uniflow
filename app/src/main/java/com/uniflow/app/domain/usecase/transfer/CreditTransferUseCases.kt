package com.uniflow.app.domain.usecase.transfer

import com.uniflow.app.domain.common.IdGenerator
import com.uniflow.app.domain.common.TransactionRunner
import com.uniflow.app.domain.model.AttemptStatus
import com.uniflow.app.domain.model.CreditTransfer
import com.uniflow.app.domain.model.CurriculumOrigin
import com.uniflow.app.domain.repository.AcademicRecordRepository
import com.uniflow.app.domain.repository.CreditTransferRepository
import com.uniflow.app.domain.repository.CurriculumRepository
import com.uniflow.app.domain.repository.StudentProgramRepository
import kotlinx.coroutines.flow.Flow
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

/*
 * Convalidaciones (#27, PRODUCT_SPEC §6.5). Una convalidación da la asignatura por aprobada sin
 * crear un intento: el historial de intentos se conserva tal cual.
 *
 * Reglas:
 * - Una por asignatura y programa.
 * - No se convalida una asignatura ya aprobada (por un intento) ni una con un intento en curso.
 * - Una asignatura convalidada no admite intentos nuevos (RegisterAttemptUseCase).
 * - Se puede corregir o eliminar.
 */

data class CreditTransferInput(
    val sourceInstitution: String,
    val sourceSubjectName: String? = null,
    val resolutionDate: LocalDate? = null,
    val notes: String? = null,
)

enum class CreditTransferError {
    INSTITUTION_REQUIRED,

    /** Ya está aprobada o exonerada por un intento. */
    ALREADY_APPROVED,

    /** Tiene un intento en curso. */
    ATTEMPT_IN_PROGRESS,

    /** Ya tiene una convalidación. */
    ALREADY_TRANSFERRED,

    /** La asignatura es personal de otro programa. */
    SUBJECT_NOT_IN_PROGRAM,
}

sealed interface CreditTransferResult<out T> {
    data class Success<T>(val value: T) : CreditTransferResult<T>
    data class Invalid(val errors: Set<CreditTransferError>) : CreditTransferResult<Nothing>
    data object NotFound : CreditTransferResult<Nothing>
}

private fun String?.cleaned(): String? = this?.trim()?.takeIf { it.isNotEmpty() }

class RegisterCreditTransferUseCase @Inject constructor(
    private val programRepository: StudentProgramRepository,
    private val curriculumRepository: CurriculumRepository,
    private val recordRepository: AcademicRecordRepository,
    private val transferRepository: CreditTransferRepository,
    private val transactionRunner: TransactionRunner,
    private val idGenerator: IdGenerator,
    private val clock: Clock,
) {
    suspend operator fun invoke(programId: String, subjectId: String, input: CreditTransferInput): CreditTransferResult<CreditTransfer> =
        transactionRunner.run {
            programRepository.getProgram(programId) ?: return@run CreditTransferResult.NotFound
            val subject = curriculumRepository.getSubject(subjectId) ?: return@run CreditTransferResult.NotFound
            val attempts = recordRepository.getHistory(programId, subjectId)?.attempts.orEmpty()
            val errors = buildSet {
                if (input.sourceInstitution.isBlank()) add(CreditTransferError.INSTITUTION_REQUIRED)
                if (subject.origin == CurriculumOrigin.CUSTOM && subject.ownerProgramId != programId) add(CreditTransferError.SUBJECT_NOT_IN_PROGRAM)
                if (attempts.any { it.status.isApproved }) add(CreditTransferError.ALREADY_APPROVED)
                if (attempts.any { it.status == AttemptStatus.IN_PROGRESS }) add(CreditTransferError.ATTEMPT_IN_PROGRESS)
                if (transferRepository.getTransfer(programId, subjectId) != null) add(CreditTransferError.ALREADY_TRANSFERRED)
            }
            if (errors.isNotEmpty()) return@run CreditTransferResult.Invalid(errors)

            val now = clock.instant()
            val transfer = CreditTransfer(
                id = idGenerator.newId(),
                studentProgramId = programId,
                subjectId = subjectId,
                sourceInstitution = input.sourceInstitution.trim(),
                sourceSubjectName = input.sourceSubjectName.cleaned(),
                resolutionDate = input.resolutionDate,
                notes = input.notes.cleaned(),
                createdAt = now,
                updatedAt = now,
            )
            transferRepository.create(transfer)
            CreditTransferResult.Success(transfer)
        }
}

class UpdateCreditTransferUseCase @Inject constructor(
    private val transferRepository: CreditTransferRepository,
    private val clock: Clock,
) {
    suspend operator fun invoke(transferId: String, input: CreditTransferInput): CreditTransferResult<CreditTransfer> {
        if (input.sourceInstitution.isBlank()) return CreditTransferResult.Invalid(setOf(CreditTransferError.INSTITUTION_REQUIRED))
        val current = transferRepository.getTransferById(transferId) ?: return CreditTransferResult.NotFound
        val updated = current.copy(
            sourceInstitution = input.sourceInstitution.trim(),
            sourceSubjectName = input.sourceSubjectName.cleaned(),
            resolutionDate = input.resolutionDate,
            notes = input.notes.cleaned(),
            updatedAt = clock.instant(),
        )
        if (!transferRepository.update(updated)) return CreditTransferResult.NotFound
        return CreditTransferResult.Success(updated)
    }
}

class DeleteCreditTransferUseCase @Inject constructor(
    private val transferRepository: CreditTransferRepository,
) {
    suspend operator fun invoke(transferId: String): CreditTransferResult<Unit> =
        if (transferRepository.delete(transferId)) CreditTransferResult.Success(Unit) else CreditTransferResult.NotFound
}

class GetCreditTransferUseCase @Inject constructor(
    private val transferRepository: CreditTransferRepository,
) {
    suspend operator fun invoke(programId: String, subjectId: String): CreditTransfer? = transferRepository.getTransfer(programId, subjectId)
}

class ObserveCreditTransferUseCase @Inject constructor(
    private val transferRepository: CreditTransferRepository,
) {
    operator fun invoke(programId: String, subjectId: String): Flow<CreditTransfer?> = transferRepository.observeTransfer(programId, subjectId)
}
