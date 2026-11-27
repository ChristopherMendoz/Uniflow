package com.uniflow.app.domain.model

import com.uniflow.app.domain.usecase.schedule.ScheduleBlockError
import com.uniflow.app.domain.usecase.schedule.ScheduleBlockInput
import com.uniflow.app.domain.usecase.schedule.ScheduleBlockValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.TUESDAY
import java.time.Instant

class ScheduleConflictsTest {

    private fun block(id: String, day: DayOfWeek, start: Int, end: Int) =
        ScheduleBlock(id, "h", null, id, day, start, end, null, null, null, Instant.EPOCH, Instant.EPOCH)

    private fun h(hour: Int, minute: Int = 0) = hour * 60 + minute

    @Test
    fun intervalosQueSeCruzan_chocan_enAmbosSentidos() {
        val a = block("a", MONDAY, h(8), h(10))
        val b = block("b", MONDAY, h(9), h(11))
        assertTrue(ScheduleConflicts.overlaps(a, b))
        assertTrue(ScheduleConflicts.overlaps(b, a))
        assertEquals(mapOf("a" to listOf("b"), "b" to listOf("a")), ScheduleConflicts.detect(listOf(a, b)))
    }

    @Test
    fun bloquesQueSoloSeTocan_noChocan() {
        val a = block("a", MONDAY, h(8), h(10))
        val b = block("b", MONDAY, h(10), h(12))
        assertFalse(ScheduleConflicts.overlaps(a, b))
        assertTrue(ScheduleConflicts.detect(listOf(a, b)).isEmpty())
    }

    @Test
    fun mismoHorarioEnDiasDistintos_noChoca() {
        assertTrue(ScheduleConflicts.detect(listOf(block("a", MONDAY, h(8), h(10)), block("b", TUESDAY, h(8), h(10)))).isEmpty())
    }

    @Test
    fun bloqueContenidoEnOtro_yVariosALaVez() {
        val largo = block("largo", MONDAY, h(7), h(13))
        val corto = block("corto", MONDAY, h(8), h(9))
        val tarde = block("tarde", MONDAY, h(12, 30), h(14))
        val libre = block("libre", MONDAY, h(14), h(15))
        val result = ScheduleConflicts.detect(listOf(tarde, libre, corto, largo))
        assertEquals(setOf("corto", "tarde"), result["largo"]?.toSet())
        assertEquals(listOf("largo"), result["corto"])
        assertEquals(listOf("largo"), result["tarde"])
        assertFalse("libre" in result)
    }

    @Test
    fun unBloqueNoChocaConsigoMismo() {
        val a = block("a", MONDAY, h(8), h(10))
        assertFalse(ScheduleConflicts.overlaps(a, a))
    }

    @Test
    fun validacion_horasYNombre() {
        val ok = ScheduleBlockInput(subjectId = "s", dayOfWeek = MONDAY, startMinute = h(8), endMinute = h(10))
        assertTrue(ScheduleBlockValidator.validate(ok).isEmpty())
        assertEquals(setOf(ScheduleBlockError.INVALID_TIME), ScheduleBlockValidator.validate(ok.copy(endMinute = h(8))))
        assertEquals(setOf(ScheduleBlockError.INVALID_TIME), ScheduleBlockValidator.validate(ok.copy(startMinute = h(11))))
        assertEquals(setOf(ScheduleBlockError.INVALID_TIME), ScheduleBlockValidator.validate(ok.copy(endMinute = 24 * 60 + 1)))
        assertTrue("Hasta las 24:00", ScheduleBlockValidator.validate(ok.copy(endMinute = 24 * 60)).isEmpty())
        assertEquals(setOf(ScheduleBlockError.NAME_REQUIRED), ScheduleBlockValidator.validate(ok.copy(subjectId = null, title = "  ")))
        assertTrue(ScheduleBlockValidator.validate(ok.copy(subjectId = null, title = "Trabajo")).isEmpty())
    }
}
