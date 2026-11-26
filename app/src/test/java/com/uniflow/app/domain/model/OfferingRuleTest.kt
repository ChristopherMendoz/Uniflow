package com.uniflow.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

/** Regla de oferta por parte del año (#92). Pura: sin Android. */
class OfferingRuleTest {

    private fun curricular(sequence: Int, type: PeriodType = PeriodType.SEMESTER) = CurriculumPeriod("c$sequence", "v", "P$sequence", sequence, type)

    private fun real(term: Int?, type: PeriodType = PeriodType.SEMESTER) =
        AcademicPeriod("r", "prog", "2027", type, null, null, AcademicPeriodStatus.PLANNED, Instant.EPOCH, Instant.EPOCH, termOfYear = term)

    @Test
    fun semestres_imparesAl1ro_paresAl2do() {
        assertEquals(listOf(1, 2, 1, 2, 1, 2, 1, 2, 1, 2), (1..10).map { OfferingRule.curricularTerm(curricular(it)) })
        assertEquals(true, OfferingRule.isOffered(curricular(5), real(1)))
        assertEquals(false, OfferingRule.isOffered(curricular(6), real(1)))
        assertEquals(true, OfferingRule.isOffered(curricular(6), real(2)))
    }

    @Test
    fun cuatrimestresYTrimestres() {
        assertEquals(listOf(1, 2, 3, 1, 2, 3), (1..6).map { OfferingRule.curricularTerm(curricular(it, PeriodType.QUADRIMESTER)) })
        assertEquals(listOf(1, 2, 3, 4, 1), (1..5).map { OfferingRule.curricularTerm(curricular(it, PeriodType.TRIMESTER)) })
        assertEquals(false, OfferingRule.isOffered(curricular(4, PeriodType.QUADRIMESTER), real(2, PeriodType.QUADRIMESTER)))
    }

    @Test
    fun sinRestriccion() {
        assertNull("Años, bloques y otro no tienen partes", OfferingRule.curricularTerm(curricular(2, PeriodType.YEAR)))
        assertNull("Período real sin parte del año (no aplica)", OfferingRule.isOffered(curricular(2), real(null)))
        assertNull("Tipos distintos", OfferingRule.isOffered(curricular(2), real(1, PeriodType.QUADRIMESTER)))
        assertNull("Sin período en el plan", OfferingRule.isOffered(null, real(1)))
        assertEquals(null, OfferingRule.termsPerYear(PeriodType.OTHER))
    }
}
