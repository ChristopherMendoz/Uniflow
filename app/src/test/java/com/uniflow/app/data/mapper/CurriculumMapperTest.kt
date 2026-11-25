package com.uniflow.app.data.mapper

import com.uniflow.app.domain.model.CatalogSourceStatus
import com.uniflow.app.domain.model.Curriculum
import com.uniflow.app.domain.model.CurriculumOrigin
import com.uniflow.app.domain.model.CurriculumPeriod
import com.uniflow.app.domain.model.CurriculumSubject
import com.uniflow.app.domain.model.PlacedSubject
import com.uniflow.app.domain.model.Subject
import com.uniflow.app.domain.model.CurriculumVersion
import com.uniflow.app.domain.model.CurriculumVersionStatus
import com.uniflow.app.domain.model.PeriodType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class CurriculumMapperTest {

    @Test
    fun clavesPersistidas_sonEstables() {
        assertEquals(listOf("catalog", "custom"), CurriculumOrigin.entries.map { it.dbValue })
        assertEquals(listOf("active", "withdrawn"), CurriculumVersionStatus.entries.map { it.dbValue })
        assertEquals(
            listOf("semester", "trimester", "quadrimester", "year", "block", "other"),
            PeriodType.entries.map { it.dbValue },
        )
    }

    @Test
    fun valoresDesconocidos_noSeSustituyenSilenciosamente() {
        assertThrows(IllegalStateException::class.java) { curriculumOriginFromDb("global") }
        assertThrows(IllegalStateException::class.java) { curriculumVersionStatusFromDb("draft") }
        assertThrows(IllegalStateException::class.java) { periodTypeFromDb("bimester") }
    }

    @Test
    fun idaYVuelta_conservaTodosLosCampos() {
        val curriculum = Curriculum(
            "c", CurriculumOrigin.CATALOG, null, "sist", "Sistemas", "Plan", CatalogSourceStatus.VERIFIED, "v0",
            Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2026-02-01T00:00:00Z"),
        )
        val version = CurriculumVersion(
            "v", "c", "2024", LocalDate.of(2024, 2, 29), LocalDate.of(2030, 12, 31), CurriculumVersionStatus.WITHDRAWN,
            "r3", Instant.EPOCH, Instant.EPOCH,
        )
        val period = CurriculumPeriod("p", "v", "Trimestre 4", 4, PeriodType.TRIMESTER)

        assertEquals(curriculum, curriculum.toEntity().toDomain())
        assertEquals(version, version.toEntity().toDomain())
        assertEquals(period, period.toEntity().toDomain())
    }

    @Test
    fun asignaturas_idaYVueltaYCreditosEfectivos() {
        val subject = Subject("s", CurriculumOrigin.CUSTOM, "prog", null, "Cálculo", null, 5)
        val placement = CurriculumSubject("cs", "v", "s", null, 3, null, "Nota", "origen")
        assertEquals(subject, subject.toEntity().toDomain())
        assertEquals(placement, placement.toEntity().toDomain())

        assertEquals(5, PlacedSubject(placement, subject).effectiveCredits)
        assertEquals(3, PlacedSubject(placement.copy(credits = 3), subject).effectiveCredits)
        assertEquals(null, PlacedSubject(placement, subject.copy(defaultCredits = null)).effectiveCredits)
    }
}
