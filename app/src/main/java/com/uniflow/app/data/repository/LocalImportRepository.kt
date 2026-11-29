package com.uniflow.app.data.repository

import com.uniflow.app.core.common.dispatcher.IoDispatcher
import com.uniflow.app.data.importing.ImportDraftException
import com.uniflow.app.data.importing.ImportDraftFormat
import com.uniflow.app.data.local.importing.ImportDao
import com.uniflow.app.data.local.importing.ImportJobEntity
import com.uniflow.app.data.local.importing.ImportReviewEntity
import com.uniflow.app.data.local.importing.ImportSummaryRow
import com.uniflow.app.data.local.importing.ImportedDocumentEntity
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
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.Instant
import javax.inject.Inject

class LocalImportRepository @Inject constructor(
    private val dao: ImportDao,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ImportRepository {

    override fun observeImports(programId: String): Flow<List<ImportSummary>> =
        dao.observeSummaries(programId).map { rows -> rows.map { it.toDomain() } }.flowOn(ioDispatcher)

    override suspend fun getDocument(id: String): ImportedDocument? = withContext(ioDispatcher) { dao.getDocument(id)?.toDomain() }

    override suspend fun getJob(id: String): ImportJob? = withContext(ioDispatcher) { dao.getJob(id)?.toDomain() }

    override suspend fun getReview(id: String): ImportReview? = withContext(ioDispatcher) { dao.getReview(id)?.toDomain() }

    override suspend fun createDocument(document: ImportedDocument) = withContext(ioDispatcher) { dao.insertDocument(document.toEntity()) }

    override suspend fun createJob(job: ImportJob) = withContext(ioDispatcher) { dao.insertJob(job.toEntity()) }

    override suspend fun createReview(review: ImportReview) = withContext(ioDispatcher) {
        dao.insertReview(
            ImportReviewEntity(
                id = review.id,
                importJobId = review.importJobId,
                status = review.status.key,
                draftFormatVersion = ImportDraftFormat.VERSION,
                draftJson = ImportDraftFormat.encode(review.draft),
                createdAt = review.createdAt.toEpochMilli(),
                updatedAt = review.updatedAt.toEpochMilli(),
                confirmedAt = review.confirmedAt?.toEpochMilli(),
            ),
        )
    }

    override suspend fun finishJob(jobId: String, status: ImportJobStatus, finishedAt: Instant, errorCode: ImportErrorCode?): Boolean = withContext(ioDispatcher) {
        val current = dao.getJob(jobId)
        if (current == null || current.status != ImportJobStatus.RUNNING.key) return@withContext false
        dao.finishJob(jobId, status.key, finishedAt.toEpochMilli(), errorCode?.key) > 0
    }

    override suspend fun updateDraft(reviewId: String, draft: ExtractionResult, updatedAt: Instant): Boolean = withContext(ioDispatcher) {
        dao.updateDraft(reviewId, ImportDraftFormat.encode(draft), ImportDraftFormat.VERSION, updatedAt.toEpochMilli()) > 0
    }

    override suspend fun closeReview(reviewId: String, status: ImportReviewStatus, at: Instant): Boolean = withContext(ioDispatcher) {
        require(status != ImportReviewStatus.IN_REVIEW) { "Solo se cierra como confirmada o descartada" }
        val confirmedAt = at.toEpochMilli().takeIf { status == ImportReviewStatus.CONFIRMED }
        dao.closeReview(reviewId, status.key, at.toEpochMilli(), confirmedAt) > 0
    }

    override suspend fun deleteDocument(id: String): Boolean = withContext(ioDispatcher) { dao.deleteDocument(id) > 0 }
}

/* Claves persistidas: parte del esquema, no renombrarlas sin migración. */
internal val ImportJobStatus.key: String get() = name.lowercase()
internal val ImportReviewStatus.key: String get() = name.lowercase()
internal val ImportErrorCode.key: String get() = name.lowercase()

private inline fun <reified E : Enum<E>> fromKey(value: String, what: String): E =
    enumValues<E>().firstOrNull { it.name.lowercase() == value } ?: throw IllegalStateException("$what desconocido en la base de datos: $value")

private fun ImportedDocumentEntity.toDomain() =
    ImportedDocument(id, studentProgramId, displayName, mimeType, sizeBytes, sourceUri, retainedLocally, Instant.ofEpochMilli(createdAt))

private fun ImportedDocument.toEntity() =
    ImportedDocumentEntity(id, studentProgramId, displayName, mimeType, sizeBytes, sourceUri, retainedLocally, createdAt.toEpochMilli())

private fun ImportJobEntity.toDomain() = ImportJob(
    id = id,
    importedDocumentId = importedDocumentId,
    status = fromKey(status, "Estado de importación"),
    startedAt = Instant.ofEpochMilli(startedAt),
    finishedAt = finishedAt?.let(Instant::ofEpochMilli),
    errorCode = errorCode?.let { fromKey<ImportErrorCode>(it, "Código de error") },
)

private fun ImportJob.toEntity() = ImportJobEntity(id, importedDocumentId, status.key, startedAt.toEpochMilli(), finishedAt?.toEpochMilli(), errorCode?.key)

private fun ImportReviewEntity.toDomain(): ImportReview {
    val draft = try {
        ImportDraftFormat.decode(draftJson)
    } catch (e: ImportDraftException) {
        throw UnreadableDraftException(e.message ?: "Borrador ilegible")
    }
    return ImportReview(
        id = id,
        importJobId = importJobId,
        status = fromKey(status, "Estado de revisión"),
        draft = draft,
        createdAt = Instant.ofEpochMilli(createdAt),
        updatedAt = Instant.ofEpochMilli(updatedAt),
        confirmedAt = confirmedAt?.let(Instant::ofEpochMilli),
    )
}

private fun ImportSummaryRow.toDomain() = ImportSummary(
    documentId = documentId,
    displayName = displayName,
    mimeType = mimeType,
    createdAt = Instant.ofEpochMilli(createdAt),
    jobId = jobId,
    jobStatus = jobStatus?.let { fromKey<ImportJobStatus>(it, "Estado de importación") },
    errorCode = errorCode?.let { fromKey<ImportErrorCode>(it, "Código de error") },
    reviewId = reviewId,
    reviewStatus = reviewStatus?.let { fromKey<ImportReviewStatus>(it, "Estado de revisión") },
)
