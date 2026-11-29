package com.uniflow.app.domain.usecase.importing

import com.uniflow.app.domain.common.IdGenerator
import com.uniflow.app.domain.common.TransactionRunner
import com.uniflow.app.domain.model.ExtractionResult
import com.uniflow.app.domain.model.ImportErrorCode
import com.uniflow.app.domain.model.ImportJob
import com.uniflow.app.domain.model.ImportJobStatus
import com.uniflow.app.domain.model.ImportReview
import com.uniflow.app.domain.model.ImportReviewStatus
import com.uniflow.app.domain.model.ImportSummary
import com.uniflow.app.domain.model.ImportedDocument
import com.uniflow.app.domain.model.UnreadableDraftException
import com.uniflow.app.domain.repository.ImportRepository
import com.uniflow.app.domain.repository.StudentProgramRepository
import kotlinx.coroutines.flow.Flow
import java.time.Clock
import javax.inject.Inject

/*
 * Ciclo de vida de una importación (#44, DATABASE_SCHEMA §3.10):
 * documento → ejecución (en curso → terminada o fallida) → borrador en revisión → confirmado (#50)
 * o descartado. Nada de esto escribe en las tablas del pensum: el plan del programa no lo ve.
 */

/** Validación estructural del borrador (pura). Las dudas de contenido son advertencias, no errores. */
object ExtractionResultValidator {
    /** Límite defensivo: un borrador más grande indica un error del extractor. */
    const val MAX_SUBJECTS = 2_000

    /** `null` si es coherente; si no, el motivo (sin texto del documento). */
    fun problem(result: ExtractionResult): String? {
        val curriculum = result.curriculum
        val subjects = curriculum.allSubjects
        if (subjects.size > MAX_SUBJECTS) return "Demasiadas asignaturas"
        val periodKeys = curriculum.periods.map { it.key }
        val subjectKeys = subjects.map { it.key }
        if (periodKeys.any { it.isBlank() } || subjectKeys.any { it.isBlank() }) return "Clave vacía"
        if (periodKeys.toSet().size != periodKeys.size) return "Período repetido"
        if (subjectKeys.toSet().size != subjectKeys.size) return "Asignatura repetida"
        val known = subjectKeys.toSet()
        subjects.flatMap { it.requirements }.forEach { requirement ->
            if (requirement.group < 1) return "Grupo de requisitos no válido"
            if (requirement.resolvedSubjectKey != null && requirement.resolvedSubjectKey !in known) return "Requisito que apunta a una asignatura inexistente"
        }
        val pages = buildList {
            add(curriculum.name.source)
            curriculum.periods.forEach { add(it.name.source); add(it.sequence.source) }
            subjects.forEach { s -> add(s.code.source); add(s.name.source); s.requirements.forEach { add(it.reference.source) } }
        }.mapNotNull { it?.page } + result.warnings.mapNotNull { it.page }
        if (pages.any { it < 1 || (result.pageCount != null && it > result.pageCount) }) return "Página fuera de rango"
        result.warnings.forEach { warning ->
            if (warning.periodKey != null && warning.periodKey !in periodKeys) return "Advertencia de un período inexistente"
            if (warning.subjectKey != null && warning.subjectKey !in known) return "Advertencia de una asignatura inexistente"
        }
        return null
    }
}

sealed interface ImportResult<out T> {
    data class Success<T>(val value: T) : ImportResult<T>

    /** El borrador o el estado no lo permiten; [code] para el mensaje (IMPORT_PIPELINE §9). */
    data class Invalid(val code: ImportErrorCode) : ImportResult<Nothing>

    /** No existe, es de otro programa o ya no está en el estado esperado. */
    data object NotFound : ImportResult<Nothing>
}

/** Lo que se sabe del archivo elegido (#45 lo valida antes). */
data class DocumentInput(val displayName: String, val mimeType: String, val sizeBytes: Long, val sourceUri: String?, val retainLocally: Boolean = false)

data class StartedImport(val documentId: String, val jobId: String)

/** Registra el documento y abre su ejecución. Por defecto no se conserva el original. */
class StartImportUseCase @Inject constructor(
    private val programs: StudentProgramRepository,
    private val imports: ImportRepository,
    private val transactionRunner: TransactionRunner,
    private val idGenerator: IdGenerator,
    private val clock: Clock,
) {
    suspend operator fun invoke(programId: String, input: DocumentInput): ImportResult<StartedImport> {
        if (input.displayName.isBlank() || input.mimeType.isBlank() || input.sizeBytes < 0) return ImportResult.Invalid(ImportErrorCode.VALIDATION_ERROR)
        return transactionRunner.run {
            programs.getProgram(programId) ?: return@run ImportResult.NotFound
            val now = clock.instant()
            val document = ImportedDocument(idGenerator.newId(), programId, input.displayName.trim(), input.mimeType, input.sizeBytes, input.sourceUri, input.retainLocally, now)
            val job = ImportJob(idGenerator.newId(), document.id, ImportJobStatus.RUNNING, now, null, null)
            imports.createDocument(document)
            imports.createJob(job)
            ImportResult.Success(StartedImport(document.id, job.id))
        }
    }
}

/** Termina la ejecución con un borrador para revisar. Un borrador incoherente la marca como fallida. */
class CompleteExtractionUseCase @Inject constructor(
    private val imports: ImportRepository,
    private val transactionRunner: TransactionRunner,
    private val idGenerator: IdGenerator,
    private val clock: Clock,
) {
    suspend operator fun invoke(jobId: String, result: ExtractionResult): ImportResult<String> = transactionRunner.run {
        val job = imports.getJob(jobId)?.takeIf { it.status == ImportJobStatus.RUNNING } ?: return@run ImportResult.NotFound
        val now = clock.instant()
        if (ExtractionResultValidator.problem(result) != null) {
            imports.finishJob(job.id, ImportJobStatus.FAILED, now, ImportErrorCode.VALIDATION_ERROR)
            return@run ImportResult.Invalid(ImportErrorCode.VALIDATION_ERROR)
        }
        val review = ImportReview(idGenerator.newId(), job.id, ImportReviewStatus.IN_REVIEW, result, now, now, null)
        imports.finishJob(job.id, ImportJobStatus.SUCCEEDED, now, null)
        imports.createReview(review)
        ImportResult.Success(review.id)
    }
}

/** Termina la ejecución con un error de IMPORT_PIPELINE §9. */
class FailImportUseCase @Inject constructor(
    private val imports: ImportRepository,
    private val clock: Clock,
) {
    suspend operator fun invoke(jobId: String, code: ImportErrorCode): ImportResult<Unit> =
        if (imports.finishJob(jobId, ImportJobStatus.FAILED, clock.instant(), code)) ImportResult.Success(Unit) else ImportResult.NotFound
}

class CancelImportUseCase @Inject constructor(
    private val imports: ImportRepository,
    private val clock: Clock,
) {
    suspend operator fun invoke(jobId: String): ImportResult<Unit> =
        if (imports.finishJob(jobId, ImportJobStatus.CANCELLED, clock.instant(), null)) ImportResult.Success(Unit) else ImportResult.NotFound
}

/** Lee un borrador del programa. Uno ilegible se informa como error de validación, sin romper la app. */
class GetImportReviewUseCase @Inject constructor(
    private val imports: ImportRepository,
) {
    suspend operator fun invoke(programId: String, reviewId: String): ImportResult<ImportReview> {
        val review = try {
            imports.getReview(reviewId)
        } catch (e: UnreadableDraftException) {
            return ImportResult.Invalid(ImportErrorCode.VALIDATION_ERROR)
        } ?: return ImportResult.NotFound
        val job = imports.getJob(review.importJobId) ?: return ImportResult.NotFound
        imports.getDocument(job.importedDocumentId)?.takeIf { it.studentProgramId == programId } ?: return ImportResult.NotFound
        return ImportResult.Success(review)
    }
}

/** Guarda las correcciones del usuario sobre el borrador, solo mientras está en revisión. */
class SaveImportDraftUseCase @Inject constructor(
    private val getReview: GetImportReviewUseCase,
    private val imports: ImportRepository,
    private val clock: Clock,
) {
    suspend operator fun invoke(programId: String, reviewId: String, draft: ExtractionResult): ImportResult<Unit> {
        when (val current = getReview(programId, reviewId)) {
            is ImportResult.Success -> if (current.value.status != ImportReviewStatus.IN_REVIEW) return ImportResult.NotFound
            is ImportResult.Invalid -> Unit // Se puede reemplazar un borrador ilegible por uno válido.
            ImportResult.NotFound -> return ImportResult.NotFound
        }
        if (ExtractionResultValidator.problem(draft) != null) return ImportResult.Invalid(ImportErrorCode.VALIDATION_ERROR)
        return if (imports.updateDraft(reviewId, draft, clock.instant())) ImportResult.Success(Unit) else ImportResult.NotFound
    }
}

/** Descarta una importación: borra el documento, sus ejecuciones y borradores. El pensum no cambia. */
class DiscardImportUseCase @Inject constructor(
    private val imports: ImportRepository,
) {
    suspend operator fun invoke(programId: String, documentId: String): ImportResult<Unit> {
        imports.getDocument(documentId)?.takeIf { it.studentProgramId == programId } ?: return ImportResult.NotFound
        return if (imports.deleteDocument(documentId)) ImportResult.Success(Unit) else ImportResult.NotFound
    }
}

class ObserveImportsUseCase @Inject constructor(
    private val imports: ImportRepository,
) {
    operator fun invoke(programId: String): Flow<List<ImportSummary>> = imports.observeImports(programId)
}
