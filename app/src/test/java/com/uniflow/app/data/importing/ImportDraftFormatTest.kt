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
import com.uniflow.app.domain.model.RequirementKind
import com.uniflow.app.domain.model.SourceRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Formato 1 del borrador de importación (#44): ida y vuelta y rechazo de borradores incoherentes. */
class ImportDraftFormatTest {

    private fun field(value: String?, page: Int? = 1) = ExtractedField(value, FieldConfidence.MEDIUM, SourceRef(page, value), needsReview = value == null)

    private val sample = ExtractionResult(
        documentName = "pensum.pdf",
        detectedLanguage = "es",
        pageCount = 2,
        curriculum = ExtractedCurriculum(
            name = field("Plan de prueba"),
            periods = listOf(
                ExtractedPeriod(
                    key = "p1",
                    name = field("Semestre 1"),
                    sequence = ExtractedField(1, FieldConfidence.HIGH, SourceRef(1, "I")),
                    subjects = listOf(
                        ExtractedSubject("s1", field("MAT-1"), field("Cálculo")),
                        ExtractedSubject(
                            "s2", field(null), field("Física", page = 2),
                            requirements = listOf(
                                ExtractedRequirement(RequirementKind.PASSED, 1, field("MAT-1"), resolvedSubjectKey = "s1"),
                                ExtractedRequirement(RequirementKind.TAKEN, 2, field("QUI-9"), resolvedSubjectKey = null),
                            ),
                        ),
                    ),
                ),
            ),
            unassigned = listOf(ExtractedSubject("s3", field(null), field(null), skipped = true)),
        ),
        warnings = listOf(
            ExtractionWarning(ExtractionWarningCode.UNKNOWN_REQUIREMENT, page = 2, subjectKey = "s2"),
            ExtractionWarning(ExtractionWarningCode.PARTIAL_EXTRACTION),
        ),
        isPartial = true,
    )

    @Test
    fun idaYVuelta_conservaTodo() {
        val json = ImportDraftFormat.encode(sample)
        assertTrue(json.contains("\"format\":\"uniflow-import-draft\""))
        assertTrue("Claves estables en minúsculas", json.contains("\"kind\":\"passed\"") && json.contains("\"code\":\"unknown_requirement\""))
        assertEquals(sample, ImportDraftFormat.decode(json))
    }

    @Test
    fun camposDesconocidos_seIgnoran() {
        val json = ImportDraftFormat.encode(sample).replaceFirst("{", "{\"futuro\":true,")
        assertEquals(sample, ImportDraftFormat.decode(json))
    }

    @Test
    fun formatoAjenoOMasNuevo_seRechaza() {
        val json = ImportDraftFormat.encode(sample)
        assertThrows(ImportDraftException::class.java) { ImportDraftFormat.decode("no es json") }
        assertThrows(ImportDraftException::class.java) { ImportDraftFormat.decode(json.replace("uniflow-import-draft", "otro")) }
        assertThrows(ImportDraftException::class.java) { ImportDraftFormat.decode(json.replace("\"formatVersion\":1", "\"formatVersion\":2")) }
        assertThrows(ImportDraftException::class.java) { ImportDraftFormat.decode(json.replace("\"kind\":\"passed\"", "\"kind\":\"recomendada\"")) }
    }

    @Test
    fun estructuraIncoherente_seRechaza() {
        fun rejects(result: ExtractionResult) = assertThrows(ImportDraftException::class.java) { ImportDraftFormat.decode(ImportDraftFormat.encode(result)) }
        val period = sample.curriculum.periods.single()
        rejects(sample.copy(curriculum = sample.curriculum.copy(unassigned = listOf(ExtractedSubject("s1", field(null), field("Repetida"))))))
        rejects(sample.copy(curriculum = sample.curriculum.copy(periods = listOf(period, period))))
        rejects(sample.copy(pageCount = 1)) // Hay fuentes en la página 2.
        rejects(sample.copy(warnings = listOf(ExtractionWarning(ExtractionWarningCode.DUPLICATE_CODE, subjectKey = "nadie"))))
        val broken = period.subjects[1].copy(requirements = listOf(ExtractedRequirement(RequirementKind.PASSED, 1, field("X"), resolvedSubjectKey = "nadie")))
        rejects(sample.copy(curriculum = sample.curriculum.copy(periods = listOf(period.copy(subjects = listOf(period.subjects[0], broken))))))
        val badGroup = period.subjects[1].copy(requirements = listOf(ExtractedRequirement(RequirementKind.PASSED, 0, field("X"))))
        rejects(sample.copy(curriculum = sample.curriculum.copy(periods = listOf(period.copy(subjects = listOf(period.subjects[0], badGroup))))))
    }
}
