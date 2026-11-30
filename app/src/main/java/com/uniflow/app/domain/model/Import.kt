package com.uniflow.app.domain.model

import java.time.Instant

/*
 * Importación de documentos (DATABASE_SCHEMA §3.10, IMPORT_PIPELINE §5). Lo extraído es un
 * borrador: vive aislado de las tablas del pensum hasta que el usuario lo revisa y confirma (#50).
 */

/** Documento elegido por el usuario (SAF). Por defecto no se conserva el original. */
data class ImportedDocument(
    val id: String,
    val studentProgramId: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    /** URI de SAF; puede dejar de ser accesible. */
    val sourceUri: String?,
    val retainedLocally: Boolean,
    val createdAt: Instant,
)

/** Ejecución del pipeline sobre un documento. */
data class ImportJob(
    val id: String,
    val importedDocumentId: String,
    val status: ImportJobStatus,
    val startedAt: Instant,
    val finishedAt: Instant?,
    val errorCode: ImportErrorCode?,
)

enum class ImportJobStatus {
    RUNNING,

    /** Extracción terminada: hay un borrador para revisar. */
    SUCCEEDED,
    FAILED,
    CANCELLED,
}

/** Códigos de IMPORT_PIPELINE §9. El mensaje lo compone la UI; nunca se guarda texto del documento. */
enum class ImportErrorCode {
    FILE_NOT_ACCESSIBLE,
    UNSUPPORTED_FORMAT,
    PROTECTED_DOCUMENT,
    CORRUPT_DOCUMENT,
    NO_EXTRACTABLE_TEXT,
    OCR_UNAVAILABLE,
    OUT_OF_MEMORY,
    VALIDATION_ERROR,
}

/** Revisión del borrador por el usuario. */
data class ImportReview(
    val id: String,
    val importJobId: String,
    val status: ImportReviewStatus,
    val draft: ExtractionResult,
    val createdAt: Instant,
    val updatedAt: Instant,
    val confirmedAt: Instant?,
)

enum class ImportReviewStatus {
    /** Pendiente o en edición. */
    IN_REVIEW,

    /** Confirmado: ya se creó el pensum (#50). El borrador se conserva como procedencia. */
    CONFIRMED,
    DISCARDED,
}

/**
 * Resultado de extracción, independiente del formato y del proveedor (IMPORT_PIPELINE §5).
 * Sin créditos: UniFlow no los maneja.
 *
 * @property isPartial la extracción no cubrió todo el documento; la revisión debe advertirlo.
 */
data class ExtractionResult(
    val documentName: String,
    val detectedLanguage: String?,
    val pageCount: Int?,
    val curriculum: ExtractedCurriculum,
    val warnings: List<ExtractionWarning> = emptyList(),
    val isPartial: Boolean = false,
)

/**
 * Confianza **heurística** del extractor, no una probabilidad calibrada (IMPORT_PIPELINE §5). Se
 * muestra como «revisar» o «dudoso», nunca como porcentaje.
 */
enum class FieldConfidence { HIGH, MEDIUM, LOW }

/** De dónde salió un valor: página (desde 1) y fragmento original, para mostrarlo en la revisión. */
data class SourceRef(val page: Int?, val text: String?)

data class ExtractedField<T>(
    val value: T?,
    val confidence: FieldConfidence? = null,
    val source: SourceRef? = null,
    val needsReview: Boolean = value == null,
)

data class ExtractedCurriculum(
    val name: ExtractedField<String>,
    val periods: List<ExtractedPeriod>,
    /** Asignaturas que no se pudieron ubicar en un período. */
    val unassigned: List<ExtractedSubject> = emptyList(),
) {
    val allSubjects: List<ExtractedSubject> get() = periods.flatMap { it.subjects } + unassigned
}

/** [key]: identificador estable dentro del borrador, para referencias y ediciones. */
data class ExtractedPeriod(
    val key: String,
    val name: ExtractedField<String>,
    val sequence: ExtractedField<Int>,
    val subjects: List<ExtractedSubject>,
    /** Tipo detectado (semestre, trimestre…), para crear el pensum (#50); `null` si no se reconoció (#49). */
    val periodType: PeriodType? = null,
)

data class ExtractedSubject(
    val key: String,
    val code: ExtractedField<String>,
    val name: ExtractedField<String>,
    val requirements: List<ExtractedRequirement> = emptyList(),
    /** El usuario la omitió en la revisión: no se importará. */
    val skipped: Boolean = false,
)

/**
 * Requisito tal como aparece en el documento. AND/OR estructurado: [group] numera las alternativas
 * (se cumple un grupo completo; dentro del grupo, todas las condiciones).
 *
 * @property reference código o nombre de la asignatura requerida, tal como está escrito.
 * @property resolvedSubjectKey asignatura del borrador a la que apunta, si se pudo resolver.
 */
data class ExtractedRequirement(
    val kind: RequirementKind,
    val group: Int,
    val reference: ExtractedField<String>,
    val resolvedSubjectKey: String? = null,
)

/** Advertencia no bloqueante (IMPORT_PIPELINE §6). [subjectKey]/[periodKey] señalan a qué afecta. */
data class ExtractionWarning(
    val code: ExtractionWarningCode,
    val page: Int? = null,
    val periodKey: String? = null,
    val subjectKey: String? = null,
)

enum class ExtractionWarningCode {
    SUBJECT_WITHOUT_NAME,
    DUPLICATE_CODE,
    POSSIBLE_DUPLICATE_NAME,
    PERIOD_WITHOUT_SEQUENCE,
    UNKNOWN_REQUIREMENT,
    REQUIREMENT_CYCLE,
    LOW_QUALITY_TEXT,
    MISALIGNED_TABLE,
    PARTIAL_EXTRACTION,

    /** Malla en diagrama: una flecha toca un recuadro pero no se pudo seguir hasta el otro. */
    UNREADABLE_LINK,
}

/** Resumen de una importación para listarla. */
data class ImportSummary(
    val documentId: String,
    val displayName: String,
    val mimeType: String,
    val createdAt: Instant,
    val jobId: String?,
    val jobStatus: ImportJobStatus?,
    val errorCode: ImportErrorCode?,
    val reviewId: String?,
    val reviewStatus: ImportReviewStatus?,
)

/** El borrador guardado no se puede leer (formato desconocido o incoherente). Nunca lleva texto del documento. */
class UnreadableDraftException(message: String) : Exception(message)
