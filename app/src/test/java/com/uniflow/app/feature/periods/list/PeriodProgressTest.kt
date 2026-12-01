package com.uniflow.app.feature.periods.list

import com.uniflow.app.domain.model.AcademicPeriod
import com.uniflow.app.domain.model.AcademicPeriodStatus
import com.uniflow.app.domain.model.PeriodType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/** Progreso del período actual por días transcurridos (#133). */
class PeriodProgressTest {

    private fun period(start: LocalDate?, end: LocalDate?) =
        AcademicPeriod("1", "p", "2026 – II", PeriodType.SEMESTER, start, end, AcademicPeriodStatus.IN_PROGRESS, Instant.EPOCH, Instant.EPOCH)

    // 10 días: del 1 al 10.
    private val tenDays = period(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 10))

    @Test
    fun aMitadDePeriodo() {
        assertEquals(0.5f, PeriodProgress.fraction(tenDays, LocalDate.of(2026, 3, 5))!!, 0.0001f)
    }

    @Test
    fun antesDeEmpezar_esCero_yDespuesDeTerminar_esUno() {
        assertEquals(0f, PeriodProgress.fraction(tenDays, LocalDate.of(2026, 2, 20))!!, 0.0001f)
        assertEquals(1f, PeriodProgress.fraction(tenDays, LocalDate.of(2026, 4, 1))!!, 0.0001f)
    }

    @Test
    fun elUltimoDia_completa() {
        assertEquals(1f, PeriodProgress.fraction(tenDays, LocalDate.of(2026, 3, 10))!!, 0.0001f)
    }

    @Test
    fun sinFechas_oFinAntesDelInicio_noHayProgreso() {
        assertNull(PeriodProgress.fraction(period(null, LocalDate.of(2026, 3, 10)), LocalDate.of(2026, 3, 5)))
        assertNull(PeriodProgress.fraction(period(LocalDate.of(2026, 3, 10), LocalDate.of(2026, 3, 1)), LocalDate.of(2026, 3, 5)))
    }
}
