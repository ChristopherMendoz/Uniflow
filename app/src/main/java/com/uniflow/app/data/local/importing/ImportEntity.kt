package com.uniflow.app.data.local.importing

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.uniflow.app.data.local.program.StudentProgramEntity
import kotlinx.coroutines.flow.Flow

/*
 * Importación de documentos (esquema v19, DATABASE_SCHEMA §3.10 y §8). Tablas de trabajo,
 * aisladas del pensum: nada de aquí se consulta como plan del programa hasta confirmarlo (#50).
 * Todas en CASCADE: son datos temporales sin valor propio fuera de su importación.
 */

@Entity(
    tableName = "imported_document",
    foreignKeys = [
        ForeignKey(
            entity = StudentProgramEntity::class,
            parentColumns = ["id"],
            childColumns = ["student_program_id"],
            onDelete = ForeignKey.CASCADE,
            onUpdate = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index(value = ["student_program_id"])],
)
data class ImportedDocumentEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "student_program_id") val studentProgramId: String,
    @ColumnInfo(name = "display_name") val displayName: String,
    @ColumnInfo(name = "mime_type") val mimeType: String,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long,
    @ColumnInfo(name = "source_uri") val sourceUri: String?,
    @ColumnInfo(name = "retained_locally") val retainedLocally: Boolean,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

/** `status`: `running`, `succeeded`, `failed` o `cancelled`. `error_code`: IMPORT_PIPELINE §9, en minúsculas. */
@Entity(
    tableName = "import_job",
    foreignKeys = [
        ForeignKey(
            entity = ImportedDocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["imported_document_id"],
            onDelete = ForeignKey.CASCADE,
            onUpdate = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index(value = ["imported_document_id"])],
)
data class ImportJobEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "imported_document_id") val importedDocumentId: String,
    @ColumnInfo(name = "status") val status: String,
    @ColumnInfo(name = "started_at") val startedAt: Long,
    @ColumnInfo(name = "finished_at") val finishedAt: Long?,
    @ColumnInfo(name = "error_code") val errorCode: String?,
)

/**
 * Borrador en revisión: `draft_json` en el formato versionado de `ImportDraftFormat`.
 * `UNIQUE(import_job_id)`: una revisión por ejecución. `status`: `in_review`, `confirmed` o `discarded`.
 */
@Entity(
    tableName = "import_review",
    foreignKeys = [
        ForeignKey(
            entity = ImportJobEntity::class,
            parentColumns = ["id"],
            childColumns = ["import_job_id"],
            onDelete = ForeignKey.CASCADE,
            onUpdate = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index(value = ["import_job_id"], unique = true)],
)
data class ImportReviewEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "import_job_id") val importJobId: String,
    @ColumnInfo(name = "status") val status: String,
    @ColumnInfo(name = "draft_format_version") val draftFormatVersion: Int,
    @ColumnInfo(name = "draft_json") val draftJson: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "confirmed_at") val confirmedAt: Long?,
)

/** Fila de la lista de importaciones de un programa. */
data class ImportSummaryRow(
    @ColumnInfo(name = "document_id") val documentId: String,
    @ColumnInfo(name = "display_name") val displayName: String,
    @ColumnInfo(name = "mime_type") val mimeType: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "job_id") val jobId: String?,
    @ColumnInfo(name = "job_status") val jobStatus: String?,
    @ColumnInfo(name = "error_code") val errorCode: String?,
    @ColumnInfo(name = "review_id") val reviewId: String?,
    @ColumnInfo(name = "review_status") val reviewStatus: String?,
)

/** Las consultas se limitan a un programa o a un elemento concreto. */
@Dao
interface ImportDao {

    @Query(
        "SELECT d.id AS document_id, d.display_name, d.mime_type, d.created_at, j.id AS job_id, j.status AS job_status, " +
            "j.error_code, r.id AS review_id, r.status AS review_status FROM imported_document d " +
            "LEFT JOIN import_job j ON j.imported_document_id = d.id " +
            "LEFT JOIN import_review r ON r.import_job_id = j.id " +
            "WHERE d.student_program_id = :programId ORDER BY d.created_at DESC, j.started_at DESC",
    )
    fun observeSummaries(programId: String): Flow<List<ImportSummaryRow>>

    @Query("SELECT * FROM imported_document WHERE id = :id")
    suspend fun getDocument(id: String): ImportedDocumentEntity?

    @Query("SELECT * FROM import_job WHERE id = :id")
    suspend fun getJob(id: String): ImportJobEntity?

    @Query("SELECT * FROM import_review WHERE id = :id")
    suspend fun getReview(id: String): ImportReviewEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertDocument(document: ImportedDocumentEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertJob(job: ImportJobEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertReview(review: ImportReviewEntity)

    @Query("UPDATE import_job SET status = :status, finished_at = :finishedAt, error_code = :errorCode WHERE id = :id")
    suspend fun finishJob(id: String, status: String, finishedAt: Long, errorCode: String?): Int

    @Query("UPDATE import_review SET draft_json = :draftJson, draft_format_version = :version, updated_at = :updatedAt WHERE id = :id AND status = 'in_review'")
    suspend fun updateDraft(id: String, draftJson: String, version: Int, updatedAt: Long): Int

    @Query("UPDATE import_review SET status = :status, updated_at = :updatedAt, confirmed_at = :confirmedAt WHERE id = :id AND status = 'in_review'")
    suspend fun closeReview(id: String, status: String, updatedAt: Long, confirmedAt: Long?): Int

    /** Borra el documento y, en cascada, sus ejecuciones y borradores. */
    @Query("DELETE FROM imported_document WHERE id = :id")
    suspend fun deleteDocument(id: String): Int
}
