package com.uniflow.app.data.importing

import com.uniflow.app.domain.model.ExtractedCurriculum
import com.uniflow.app.domain.model.ExtractedField
import com.uniflow.app.domain.model.ExtractedPeriod
import com.uniflow.app.domain.model.ExtractedRequirement
import com.uniflow.app.domain.model.ExtractedSubject
import com.uniflow.app.domain.model.ExtractionResult
import com.uniflow.app.domain.model.ExtractionWarning
import com.uniflow.app.domain.model.ExtractionWarningCode
import com.uniflow.app.domain.model.FieldConfidence
import com.uniflow.app.domain.model.PeriodType
import com.uniflow.app.domain.model.RequirementKind
import com.uniflow.app.domain.model.SourceRef
import com.uniflow.app.domain.usecase.importing.ExtractionResultValidator
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/*
 * Formato 1 del borrador de importación (IMPORT_PIPELINE §5, DATABASE_SCHEMA §8 v19). Se guarda
 * como JSON en `import_review.draft_json`. No renombrar campos ni claves: los borradores guardados
 * dejarían de leerse. Las claves de enums son estables y en minúsculas, como en la base.
 */

internal object ImportDraftFormat {
    const val FORMAT = "uniflow-import-draft"
    const val VERSION = 1

    val json = Json {
        ignoreUnknownKeys = true // Versiones posteriores pueden añadir campos.
        encodeDefaults = true
    }

    fun encode(result: ExtractionResult): String = json.encodeToString(DraftJson.serializer(), result.toJson())

    /**
     * Lee y valida un borrador. Rechaza un formato desconocido o más nuevo y una estructura
     * incoherente (claves repetidas, referencias rotas, páginas o grupos fuera de rango).
     */
    fun decode(text: String): ExtractionResult {
        val draft = try {
            json.decodeFromString(DraftJson.serializer(), text)
        } catch (e: SerializationException) {
            throw ImportDraftException("JSON no válido")
        } catch (e: IllegalArgumentException) {
            throw ImportDraftException("JSON no válido")
        }
        if (draft.format != FORMAT) throw ImportDraftException("Formato desconocido")
        if (draft.formatVersion > VERSION || draft.formatVersion < 1) throw ImportDraftException("Versión de formato no admitida")
        val result = draft.toDomain()
        ExtractionResultValidator.problem(result)?.let { throw ImportDraftException(it) }
        return result
    }
}

/** El borrador guardado no se puede leer o es incoherente. No contiene texto del documento. */
internal class ImportDraftException(message: String) : Exception(message)

@Serializable
internal data class DraftJson(
    val format: String = ImportDraftFormat.FORMAT,
    val formatVersion: Int = ImportDraftFormat.VERSION,
    val documentName: String,
    val detectedLanguage: String? = null,
    val pageCount: Int? = null,
    val isPartial: Boolean = false,
    val curriculum: CurriculumJson,
    val warnings: List<WarningJson> = emptyList(),
)

@Serializable
internal data class FieldJson<T>(
    val value: T? = null,
    /** `high`, `medium` o `low`; heurística. */
    val confidence: String? = null,
    val page: Int? = null,
    val sourceText: String? = null,
    val needsReview: Boolean = false,
)

@Serializable
internal data class CurriculumJson(
    val name: FieldJson<String>,
    val periods: List<PeriodJson> = emptyList(),
    val unassigned: List<SubjectJson> = emptyList(),
)

@Serializable
internal data class PeriodJson(
    val key: String,
    val name: FieldJson<String>,
    val sequence: FieldJson<Int>,
    val subjects: List<SubjectJson> = emptyList(),
    /** Opcional y añadido en #49: los borradores anteriores lo leen como `null`. Claves de la base (`semester`…). */
    val periodType: String? = null,
)

@Serializable
internal data class SubjectJson(
    val key: String,
    val code: FieldJson<String>,
    val name: FieldJson<String>,
    val requirements: List<RequirementJson> = emptyList(),
    val skipped: Boolean = false,
)

@Serializable
internal data class RequirementJson(
    /** `passed` (prerrequisito) o `taken` (correquisito), como en la base. */
    val kind: String,
    val group: Int,
    val reference: FieldJson<String>,
    val resolvedSubjectKey: String? = null,
)

@Serializable
internal data class WarningJson(val code: String, val page: Int? = null, val periodKey: String? = null, val subjectKey: String? = null)

// ---- Conversión ----

private val FieldConfidence.key get() = name.lowercase()
private val RequirementKind.key get() = name.lowercase()
private val ExtractionWarningCode.key get() = name.lowercase()

private inline fun <reified E : Enum<E>> enumOf(key: String, what: String): E =
    enumValues<E>().firstOrNull { it.name.lowercase() == key } ?: throw ImportDraftException("$what desconocido")

private fun <T> ExtractedField<T>.toJson() = FieldJson(value, confidence?.key, source?.page, source?.text, needsReview)

private fun <T> FieldJson<T>.toDomain() = ExtractedField(
    value = value,
    confidence = confidence?.let { enumOf<FieldConfidence>(it, "Nivel de confianza") },
    source = if (page == null && sourceText == null) null else SourceRef(page, sourceText),
    needsReview = needsReview,
)

private fun ExtractedSubject.toJson() = SubjectJson(key, code.toJson(), name.toJson(), requirements.map { RequirementJson(it.kind.key, it.group, it.reference.toJson(), it.resolvedSubjectKey) }, skipped)

private fun SubjectJson.toDomain() = ExtractedSubject(
    key = key,
    code = code.toDomain(),
    name = name.toDomain(),
    requirements = requirements.map { ExtractedRequirement(enumOf(it.kind, "Tipo de requisito"), it.group, it.reference.toDomain(), it.resolvedSubjectKey) },
    skipped = skipped,
)

private fun ExtractionResult.toJson() = DraftJson(
    documentName = documentName,
    detectedLanguage = detectedLanguage,
    pageCount = pageCount,
    isPartial = isPartial,
    curriculum = CurriculumJson(
        name = curriculum.name.toJson(),
        periods = curriculum.periods.map { PeriodJson(it.key, it.name.toJson(), it.sequence.toJson(), it.subjects.map { s -> s.toJson() }, it.periodType?.name?.lowercase()) },
        unassigned = curriculum.unassigned.map { it.toJson() },
    ),
    warnings = warnings.map { WarningJson(it.code.key, it.page, it.periodKey, it.subjectKey) },
)

private fun DraftJson.toDomain() = ExtractionResult(
    documentName = documentName,
    detectedLanguage = detectedLanguage,
    pageCount = pageCount,
    curriculum = ExtractedCurriculum(
        name = curriculum.name.toDomain(),
        periods = curriculum.periods.map {
            ExtractedPeriod(it.key, it.name.toDomain(), it.sequence.toDomain(), it.subjects.map { s -> s.toDomain() }, it.periodType?.let { t -> enumOf<PeriodType>(t, "Tipo de período") })
        },
        unassigned = curriculum.unassigned.map { it.toDomain() },
    ),
    warnings = warnings.map { ExtractionWarning(enumOf(it.code, "Advertencia"), it.page, it.periodKey, it.subjectKey) },
    isPartial = isPartial,
)
