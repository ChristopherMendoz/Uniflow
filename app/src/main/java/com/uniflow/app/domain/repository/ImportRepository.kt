package com.uniflow.app.domain.repository

import com.uniflow.app.domain.model.ExtractionResult
import com.uniflow.app.domain.model.ImportErrorCode
import com.uniflow.app.domain.model.ImportJob
import com.uniflow.app.domain.model.ImportJobStatus
import com.uniflow.app.domain.model.ImportReview
import com.uniflow.app.domain.model.ImportReviewStatus
import com.uniflow.app.domain.model.ImportSummary
import com.uniflow.app.domain.model.ImportedDocument
import kotlinx.coroutines.flow.Flow
import java.time.Instant

/** Importaciones en curso o revisadas. Las reglas y transacciones pertenecen a los casos de uso. */
interface ImportRepository {
    /** Del programa, las más recientes primero. */
    fun observeImports(programId: String): Flow<List<ImportSummary>>

    suspend fun getDocument(id: String): ImportedDocument?
    suspend fun getJob(id: String): ImportJob?

    /** @throws com.uniflow.app.domain.model.UnreadableDraftException si el borrador guardado no se puede leer. */
    suspend fun getReview(id: String): ImportReview?

    suspend fun createDocument(document: ImportedDocument)
    suspend fun createJob(job: ImportJob)
    suspend fun createReview(review: ImportReview)

    /** Solo cambia una ejecución en curso; `false` si no lo está o no existe. */
    suspend fun finishJob(jobId: String, status: ImportJobStatus, finishedAt: Instant, errorCode: ImportErrorCode?): Boolean

    /** Solo en revisión; `false` si ya se confirmó, descartó o no existe. */
    suspend fun updateDraft(reviewId: String, draft: ExtractionResult, updatedAt: Instant): Boolean

    /** Pasa una revisión abierta a confirmada o descartada. */
    suspend fun closeReview(reviewId: String, status: ImportReviewStatus, at: Instant): Boolean

    /** Borra el documento con sus ejecuciones y borradores. */
    suspend fun deleteDocument(id: String): Boolean
}
