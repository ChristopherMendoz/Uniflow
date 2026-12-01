package com.uniflow.app.feature.schedule

import com.uniflow.app.domain.model.ScheduleBlock
import com.uniflow.app.domain.usecase.schedule.ScheduleEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime

/** «En curso» y «Próxima» en el horario semanal (#133). */
class ScheduleTimingTest {

    private fun entry(id: String, day: DayOfWeek, start: Int, end: Int) = ScheduleEntry(
        ScheduleBlock(id, "h", null, id, day, start, end, null, null, null, Instant.EPOCH, Instant.EPOCH),
        name = id,
    )

    // Lunes 10:30.
    private val monday1030 = LocalDateTime.of(2026, 11, 30, 10, 30)

    private val week = listOf(
        entry("lun8", DayOfWeek.MONDAY, 480, 600),
        entry("lun10", DayOfWeek.MONDAY, 600, 720),
        entry("lun14", DayOfWeek.MONDAY, 840, 960),
        entry("mie8", DayOfWeek.WEDNESDAY, 480, 600),
    )

    @Test
    fun enCurso_yLaSiguienteDeHoy() {
        val moment = ScheduleTiming.moment(week, monday1030)
        assertEquals(setOf("lun10"), moment.current)
        assertEquals("lun14", moment.next?.block?.id)
        assertEquals(0, moment.daysUntilNext)
    }

    @Test
    fun sinMasClasesHoy_laSiguienteEsOtroDia() {
        val moment = ScheduleTiming.moment(week, LocalDateTime.of(2026, 11, 30, 18, 0))
        assertEquals(emptySet<String>(), moment.current)
        assertEquals("mie8", moment.next?.block?.id)
        assertEquals(2, moment.daysUntilNext)
    }

    @Test
    fun alFinalDeLaSemana_vuelveAEmpezar() {
        val moment = ScheduleTiming.moment(week, LocalDateTime.of(2026, 12, 5, 9, 0))
        assertEquals("lun8", moment.next?.block?.id)
        assertEquals(2, moment.daysUntilNext)
    }

    @Test
    fun unaSolaClaseYaEmpezada_laProximaEsLaSemanaQueViene() {
        val moment = ScheduleTiming.moment(listOf(entry("lun10", DayOfWeek.MONDAY, 600, 720)), monday1030)
        assertEquals(setOf("lun10"), moment.current)
        assertEquals(7, moment.daysUntilNext)
    }

    @Test
    fun horarioVacio() {
        val moment = ScheduleTiming.moment(emptyList(), monday1030)
        assertNull(moment.next)
        assertNull(moment.daysUntilNext)
    }
}
