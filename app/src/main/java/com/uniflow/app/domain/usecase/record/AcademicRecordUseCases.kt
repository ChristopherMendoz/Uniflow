package com.uniflow.app.domain.usecase.record

import com.uniflow.app.domain.common.IdGenerator
import com.uniflow.app.domain.common.TransactionRunner
import com.uniflow.app.domain.academicengine.EligibilityEngine
import com.uniflow.app.domain.academicengine.PlanEntry
import com.uniflow.app.domain.model.AcademicHistory
import com.uniflow.app.domain.model.AcademicPeriod
import com.uniflow.app.domain.model.AcademicRecord
import com.uniflow.app.domain.model.AttemptStatus
import com.uniflow.app.domain.model.CourseAttempt
import com.uniflow.app.domain.model.CurriculumOrigin
import com.uniflow.app.domain.model.CurriculumPeriod
import com.uniflow.app.domain.model.Subject
import com.uniflow.app.domain.repository.AcademicPeriodRepository
import com.uniflow.app.domain.repository.AcademicRecordRepository
import com.uniflow.app.domain.repository.CreditTransferRepository
import com.uniflow.app.domain.repository.CurriculumRepository
import com.uniflow.app.domain.repository.RequirementRepository
import com.uniflow.app.domain.usecase.curriculum.ResolvedCondition
import com.uniflow.app.domain.repository.StudentProfileRepository
import com.uniflow.app.domain.repository.StudentProgramRepository
import com.uniflow.app.domain.repository.StudentCurriculumRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.time.Clock
import javax.inject.Inject

/** Datos de un intento tal como los introduce el estudiante. */
data class AttemptInput(
    val academicPeriodId: String? = null,
    val status: AttemptStatus,
    val notes: String? = null,
    /** Opción elegida, si la asignatura es de elegir (#155); debe ser una de sus opciones. */
    val electiveChoice: String? = null,
)

enum class AttemptValidationError {
    /** La asignatura es personal de otro programa. */
    SUBJECT_NOT_IN_PROGRAM,

    /** El período no existe o pertenece a otro programa. */
    PERIOD_NOT_IN_PROGRAM,

    /** Ya hay otro intento de la asignatura en ese período. */
    PERIOD_ALREADY_USED,

    /** Hay un intento en curso: primero se registra su resultado. */
    ATTEMPT_IN_PROGRESS,

    /** La asignatura ya está aprobada o exonerada. */
    ALREADY_APPROVED,

    /** En curso, aprobada o exonerada solo puede serlo el último intento. */
    STATUS_ONLY_FOR_LAST,

    /** Solo se puede eliminar el último intento, para no dejar huecos en la numeración. */
    NOT_LAST_ATTEMPT,

    /** La opción elegida no es una de las opciones de la asignatura. */
    ELECTIVE_CHOICE_INVALID,
}

sealed interface AcademicRecordResult<out T> {
    data class Success<T>(val value: T) : AcademicRecordResult<T>
    data class Invalid(val errors: Set<AttemptValidationError>) : AcademicRecordResult<Nothing>
    data object NotFound : AcademicRecordResult<Nothing>
}

/** Normaliza las notas: sin espacios sobrantes y `null` si quedan vacías. */
private fun String?.cleanNotes(): String? = this?.trim()?.takeIf { it.isNotEmpty() }

/** La opción elegida, si hay, debe ser una de las de la asignatura. */
private fun electiveChoiceError(choice: String?, subject: Subject): AttemptValidationError? =
    if (choice == null || choice in subject.electiveOptions) null else AttemptValidationError.ELECTIVE_CHOICE_INVALID

/** Comprueba que el período, si se indica, sea del programa. */
private suspend fun AcademicPeriodRepository.periodError(periodId: String?, programId: String): AttemptValidationError? {
    if (periodId == null) return null
    val period = getPeriod(periodId)
    return if (period?.studentProgramId == programId) null else AttemptValidationError.PERIOD_NOT_IN_PROGRAM
}

/**
 * Registra un intento nuevo de una asignatura en un programa, creando su registro si es el
 * primero, y recalcula el estado consolidado. Todo en una transacción: los intentos anteriores
 * no se modifican.
 */
class RegisterAttemptUseCase @Inject constructor(
    private val profileRepository: StudentProfileRepository,
    private val programRepository: StudentProgramRepository,
    private val curriculumRepository: CurriculumRepository,
    private val periodRepository: AcademicPeriodRepository,
    private val recordRepository: AcademicRecordRepository,
    private val transferRepository: CreditTransferRepository,
    private val transactionRunner: TransactionRunner,
    private val idGenerator: IdGenerator,
    private val clock: Clock,
) {
    suspend operator fun invoke(programId: String, subjectId: String, input: AttemptInput): AcademicRecordResult<CourseAttempt> =
        transactionRunner.run {
            val profile = profileRepository.getProfile() ?: return@run AcademicRecordResult.NotFound
            programRepository.getProgram(programId)?.takeIf { it.studentId == profile.id }
                ?: return@run AcademicRecordResult.NotFound
            val subject = curriculumRepository.getSubject(subjectId) ?: return@run AcademicRecordResult.NotFound

            val history = recordRepository.getHistory(programId, subjectId)
            val last = history?.attempts?.lastOrNull()
            val errors = buildSet {
                if (subject.origin == CurriculumOrigin.CUSTOM && subject.ownerProgramId != programId) {
                    add(AttemptValidationError.SUBJECT_NOT_IN_PROGRAM)
                }
                periodRepository.periodError(input.academicPeriodId, programId)?.let(::add)
                electiveChoiceError(input.electiveChoice, subject)?.let(::add)
                if (last?.status == AttemptStatus.IN_PROGRESS) add(AttemptValidationError.ATTEMPT_IN_PROGRESS)
                // Convalidada (#27) cuenta como aprobada.
                if (last?.status?.isApproved == true || transferRepository.getTransfer(programId, subjectId) != null) {
                    add(AttemptValidationError.ALREADY_APPROVED)
                }
                if (input.academicPeriodId != null && history?.attempts?.any { it.academicPeriodId == input.academicPeriodId } == true) {
                    add(AttemptValidationError.PERIOD_ALREADY_USED)
                }
            }
            if (errors.isNotEmpty()) return@run AcademicRecordResult.Invalid(errors)

            val now = clock.instant()
            val record = history?.record ?: AcademicRecord(
                id = idGenerator.newId(),
                studentProgramId = programId,
                subjectId = subjectId,
                currentStatus = input.status,
                createdAt = now,
                updatedAt = now,
            ).also { recordRepository.createRecord(it) }

            val attempt = CourseAttempt(
                id = idGenerator.newId(),
                academicRecordId = record.id,
                academicPeriodId = input.academicPeriodId,
                attemptNumber = (last?.attemptNumber ?: 0) + 1,
                status = input.status,
                notes = input.notes.cleanNotes(),
                createdAt = now,
                updatedAt = now,
                electiveChoice = input.electiveChoice,
            )
            recordRepository.createAttempt(attempt)
            // El nuevo intento es el último: su estado es el consolidado.
            recordRepository.updateRecordStatus(record.id, attempt.status, now)
            AcademicRecordResult.Success(attempt)
        }
}

/**
 * Corrige un intento: su resultado, período o notas (p. ej. pasar de "en curso" a "aprobada").
 * No cambia su número ni toca los demás intentos; recalcula el estado consolidado.
 */
class UpdateAttemptUseCase @Inject constructor(
    private val curriculumRepository: CurriculumRepository,
    private val periodRepository: AcademicPeriodRepository,
    private val recordRepository: AcademicRecordRepository,
    private val transactionRunner: TransactionRunner,
    private val clock: Clock,
) {
    suspend operator fun invoke(attemptId: String, input: AttemptInput): AcademicRecordResult<CourseAttempt> =
        transactionRunner.run {
            val attempt = recordRepository.getAttempt(attemptId) ?: return@run AcademicRecordResult.NotFound
            val history = recordRepository.getHistoryById(attempt.academicRecordId) ?: return@run AcademicRecordResult.NotFound
            val subject = curriculumRepository.getSubject(history.record.subjectId) ?: return@run AcademicRecordResult.NotFound
            val isLast = history.attempts.last().id == attemptId
            val errors = buildSet {
                periodRepository.periodError(input.academicPeriodId, history.record.studentProgramId)?.let(::add)
                electiveChoiceError(input.electiveChoice, subject)?.let(::add)
                if (!isLast && input.status.isOnlyAllowedLast) add(AttemptValidationError.STATUS_ONLY_FOR_LAST)
                if (input.academicPeriodId != null &&
                    history.attempts.any { it.id != attemptId && it.academicPeriodId == input.academicPeriodId }
                ) {
                    add(AttemptValidationError.PERIOD_ALREADY_USED)
                }
            }
            if (errors.isNotEmpty()) return@run AcademicRecordResult.Invalid(errors)

            val now = clock.instant()
            val updated = attempt.copy(
                academicPeriodId = input.academicPeriodId,
                status = input.status,
                notes = input.notes.cleanNotes(),
                updatedAt = now,
                electiveChoice = input.electiveChoice,
            )
            if (!recordRepository.updateAttempt(updated)) return@run AcademicRecordResult.NotFound
            if (isLast) recordRepository.updateRecordStatus(history.record.id, updated.status, now)
            AcademicRecordResult.Success(updated)
        }
}

/**
 * Elimina el último intento (para corregir un error). Si era el único, también el registro: la
 * asignatura vuelve a estar pendiente. Si no, el estado consolidado pasa a ser el del anterior.
 */
class DeleteLastAttemptUseCase @Inject constructor(
    private val recordRepository: AcademicRecordRepository,
    private val transactionRunner: TransactionRunner,
    private val clock: Clock,
) {
    suspend operator fun invoke(attemptId: String): AcademicRecordResult<Unit> = transactionRunner.run {
        val attempt = recordRepository.getAttempt(attemptId) ?: return@run AcademicRecordResult.NotFound
        val history = recordRepository.getHistoryById(attempt.academicRecordId) ?: return@run AcademicRecordResult.NotFound
        if (history.attempts.last().id != attemptId) {
            return@run AcademicRecordResult.Invalid(setOf(AttemptValidationError.NOT_LAST_ATTEMPT))
        }

        recordRepository.deleteAttempt(attemptId)
        val previous = history.attempts.dropLast(1).lastOrNull()
        if (previous == null) {
            recordRepository.deleteRecord(history.record.id)
        } else {
            recordRepository.updateRecordStatus(history.record.id, previous.status, clock.instant())
        }
        AcademicRecordResult.Success(Unit)
    }
}

/** Resultado de registrar varias asignaturas a la vez, por ID de asignatura. */
data class BulkAttemptResult(
    val registered: List<String> = emptyList(),
    /** Tienen un intento en curso: se omiten (primero se registra su resultado). */
    val skippedInProgress: List<String> = emptyList(),
    /** Ya estaban aprobadas o exoneradas. */
    val skippedApproved: List<String> = emptyList(),
    /** Ya tienen un intento en el período elegido. */
    val skippedPeriodUsed: List<String> = emptyList(),
    /** No existen o son personales de otro programa. */
    val skippedOther: List<String> = emptyList(),
) {
    val skippedCount: Int get() = skippedInProgress.size + skippedApproved.size + skippedPeriodUsed.size + skippedOther.size
}

/**
 * Registra el mismo resultado (y período opcional) en varias asignaturas a la vez, p. ej. las
 * aprobadas antes de empezar a usar la app. Aplica a cada una las reglas de [RegisterAttemptUseCase]
 * y omite las que no lo permiten, informando por qué. Todo en una transacción: ante un fallo
 * inesperado no queda ninguna registrada a medias.
 */
class RegisterAttemptsInBulkUseCase @Inject constructor(
    private val periodRepository: AcademicPeriodRepository,
    private val registerAttempt: RegisterAttemptUseCase,
    private val transactionRunner: TransactionRunner,
) {
    suspend operator fun invoke(programId: String, subjectIds: List<String>, input: AttemptInput): AcademicRecordResult<BulkAttemptResult> {
        // El período es común a todas: si no es del programa, no se registra ninguna.
        periodRepository.periodError(input.academicPeriodId, programId)?.let { return AcademicRecordResult.Invalid(setOf(it)) }
        return transactionRunner.run {
            val registered = mutableListOf<String>()
            val inProgress = mutableListOf<String>()
            val approved = mutableListOf<String>()
            val periodUsed = mutableListOf<String>()
            val other = mutableListOf<String>()
            for (subjectId in subjectIds.distinct()) {
                when (val result = registerAttempt(programId, subjectId, input)) {
                    is AcademicRecordResult.Success -> registered += subjectId
                    is AcademicRecordResult.Invalid -> when {
                        AttemptValidationError.ATTEMPT_IN_PROGRESS in result.errors -> inProgress += subjectId
                        AttemptValidationError.ALREADY_APPROVED in result.errors -> approved += subjectId
                        AttemptValidationError.PERIOD_ALREADY_USED in result.errors -> periodUsed += subjectId
                        else -> other += subjectId
                    }
                    AcademicRecordResult.NotFound -> other += subjectId
                }
            }
            AcademicRecordResult.Success(BulkAttemptResult(registered, inProgress, approved, periodUsed, other))
        }
    }
}

/** Historial de una asignatura en un programa; `null` mientras esté pendiente (sin intentos). */
class ObserveAcademicHistoryUseCase @Inject constructor(
    private val recordRepository: AcademicRecordRepository,
) {
    operator fun invoke(programId: String, subjectId: String): Flow<AcademicHistory?> =
        recordRepository.observeHistory(programId, subjectId)
}

/** Estado consolidado de cada asignatura cursada en un programa. */
class ObserveAcademicRecordsUseCase @Inject constructor(
    private val recordRepository: AcademicRecordRepository,
) {
    operator fun invoke(programId: String): Flow<List<AcademicRecord>> = recordRepository.observeRecords(programId)
}

/** Si se cumple el requisito de una opción de elegir y, si no, qué falta. Es un aviso: no impide registrar. */
data class ElectiveOptionCheck(val satisfied: Boolean, val missing: List<ResolvedCondition>)

/** Lo necesario para registrar o corregir un intento. */
data class AttemptContext(
    val subjectName: String,
    /** Períodos reales del programa, para elegir en cuál se cursó. */
    val periods: List<AcademicPeriod>,
    /** Historial actual; `null` si la asignatura está pendiente. */
    val history: AcademicHistory?,
    /** Intento que se corrige; `null` al registrar uno nuevo. */
    val attempt: CourseAttempt?,
    /** Período de la asignatura en el plan actual, para avisar si no se ofrece en un período (#92). */
    val curricularPeriod: CurriculumPeriod? = null,
    /** Opciones entre las que se elige (#155); vacío si la asignatura no es de elegir. */
    val electiveOptions: List<String> = emptyList(),
    /**
     * Para cada opción con requisitos propios (#156), si el programa ya los cumple y qué falta. Una
     * opción que no aparece aquí no tiene requisitos propios: no hay nada que avisar.
     */
    val electiveRequirementChecks: Map<String, ElectiveOptionCheck> = emptyMap(),
) {
    val isLastAttempt: Boolean get() = attempt == null || history?.attempts?.lastOrNull()?.id == attempt.id
}

/**
 * Carga el contexto de un intento. Devuelve `null` si el programa o la asignatura no existen, o
 * si el intento indicado no pertenece a esa asignatura y programa: nunca se mezclan programas.
 */
class GetAttemptContextUseCase @Inject constructor(
    private val programRepository: StudentProgramRepository,
    private val curriculumRepository: CurriculumRepository,
    private val studentCurriculumRepository: StudentCurriculumRepository,
    private val periodRepository: AcademicPeriodRepository,
    private val recordRepository: AcademicRecordRepository,
    private val requirementRepository: RequirementRepository,
    private val transferRepository: CreditTransferRepository,
) {
    suspend operator fun invoke(programId: String, subjectId: String, attemptId: String?): AttemptContext? {
        programRepository.getProgram(programId) ?: return null
        val subject = curriculumRepository.getSubject(subjectId) ?: return null
        val history = recordRepository.getHistory(programId, subjectId)
        val attempt = attemptId?.let { id -> history?.attempts?.firstOrNull { it.id == id } ?: return null }
        val curricularPeriod = studentCurriculumRepository.getActive(programId)?.curriculumVersionId
            ?.let { version -> curriculumRepository.observePlacedSubjects(version).first().firstOrNull { it.subject.id == subjectId } }
            ?.placement?.curriculumPeriodId
            ?.let { curriculumRepository.getPeriod(it) }
        return AttemptContext(
            subject.name, periodRepository.getPeriods(programId), history, attempt, curricularPeriod, subject.electiveOptions,
            electiveChecks(programId, subject),
        )
    }

    /** Evalúa, para cada opción con requisitos propios, si el programa los cumple (#156). */
    private suspend fun electiveChecks(programId: String, subject: Subject): Map<String, ElectiveOptionCheck> {
        if (subject.electiveOptions.isEmpty()) return emptyMap()
        val versionId = studentCurriculumRepository.getActive(programId)?.curriculumVersionId ?: return emptyMap()
        val placed = curriculumRepository.observePlacedSubjects(versionId).first()
        val target = placed.firstOrNull { it.subject.id == subject.id } ?: return emptyMap()
        val tagged = requirementRepository.observeGroups(versionId).first()
            .filter { it.targetCurriculumSubjectId == target.placement.id && it.electiveOption != null }
            .groupBy { it.electiveOption!! }
        if (tagged.isEmpty()) return emptyMap()

        val entries = placed.map { PlanEntry(it.placement.id, it.subject.id) }
        val histories = recordRepository.observeHistories(programId).first().associateBy { it.record.subjectId }
        val equivalents = requirementRepository.observeEquivalentSubjects(versionId).first()
        val transferred = transferRepository.observeTransfers(programId).first().map { it.subjectId }.toSet()
        val names = placed.associate { it.placement.id to it.subject.name }
        return tagged.mapValues { (_, groups) ->
            val evaluated = EligibilityEngine.evaluate(
                entries = entries,
                groups = mapOf(target.placement.id to groups),
                equivalentSubjects = equivalents,
                histories = histories,
                transferredSubjects = transferred,
            ).getValue(target.placement.id)
            val alternative = evaluated.explainingAlternative
            ElectiveOptionCheck(
                satisfied = alternative == null || alternative.satisfied,
                missing = alternative?.missing.orEmpty().map { ResolvedCondition(it.kind, it.requiredCurriculumSubjectId, names[it.requiredCurriculumSubjectId].orEmpty()) },
            )
        }
    }
}
