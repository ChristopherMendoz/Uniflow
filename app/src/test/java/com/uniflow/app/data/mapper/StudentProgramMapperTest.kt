package com.uniflow.app.data.mapper

import com.uniflow.app.domain.model.DayShift
import com.uniflow.app.domain.model.ProgramStatus
import com.uniflow.app.domain.model.StudentProgram
import com.uniflow.app.domain.model.StudyMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class StudentProgramMapperTest {

    /** Las claves persistidas son parte del esquema: este test falla si alguien las cambia. */
    @Test
    fun clavesPersistidasDeModalidad_sonEstables() {
        val expected = mapOf(
            StudyMode.DAY to "day",
            StudyMode.SATURDAY to "saturday",
            StudyMode.SUNDAY to "sunday",
            StudyMode.EVENING to "evening",
            StudyMode.ONLINE to "online",
            StudyMode.HYBRID to "hybrid",
            StudyMode.CUSTOM to "custom",
        )
        assertEquals(expected, StudyMode.entries.associateWith { it.dbValue })
    }

    @Test
    fun clavesPersistidasDeEstado_sonEstables() {
        assertEquals(
            mapOf(ProgramStatus.ACTIVE to "active", ProgramStatus.ARCHIVED to "archived"),
            ProgramStatus.entries.associateWith { it.dbValue },
        )
    }

    @Test
    fun clavesPersistidasDeHorarioDiurno_sonEstables() {
        assertEquals(
            mapOf(
                DayShift.MORNING to "morning",
                DayShift.AFTERNOON to "afternoon",
                DayShift.MORNING_AND_AFTERNOON to "morning_afternoon",
            ),
            DayShift.entries.associateWith { it.dbValue },
        )
    }

    @Test
    fun valoresDesconocidos_noSeSustituyenSilenciosamente() {
        assertThrows(IllegalStateException::class.java) { studyModeFromDb("weekend") }
        assertThrows(IllegalStateException::class.java) { programStatusFromDb("deleted") }
        assertThrows(IllegalStateException::class.java) { dayShiftFromDb("night") }
    }

    @Test
    fun idaYVuelta_conservaElHorarioDiurno() {
        val program = StudentProgram(
            id = "p2",
            studentId = "perfil",
            customProgramName = "Medicina",
            studyMode = StudyMode.DAY,
            dayShift = DayShift.MORNING_AND_AFTERNOON,
            status = ProgramStatus.ACTIVE,
            startDate = null,
            expectedEndDate = null,
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH,
        )
        assertEquals("morning_afternoon", program.toEntity().dayShift)
        assertEquals(program, program.toEntity().toDomain())
    }

    @Test
    fun idaYVuelta_conservaFechasDeCalendarioEInstantes() {
        val program = StudentProgram(
            id = "p1",
            studentId = "perfil",
            customProgramName = "Ingeniería en Sistemas",
            studyMode = StudyMode.SATURDAY,
            status = ProgramStatus.ARCHIVED,
            startDate = LocalDate.of(2024, 2, 29),
            expectedEndDate = LocalDate.of(2028, 12, 15),
            createdAt = Instant.parse("2026-11-24T10:15:30.123Z"),
            updatedAt = Instant.parse("2026-11-25T08:00:00Z"),
        )

        val entity = program.toEntity()

        assertEquals(LocalDate.of(2024, 2, 29).toEpochDay(), entity.startDate)
        assertEquals(program, entity.toDomain())
    }

    @Test
    fun fechasNulas_seConservanComoNulas() {
        val program = StudentProgram(
            "p1", "perfil", "X", StudyMode.DAY, null, ProgramStatus.ACTIVE, null, null, Instant.EPOCH, Instant.EPOCH,
        )
        assertEquals(program, program.toEntity().toDomain())
    }

    @Test
    fun idaYVuelta_conservaLasReferenciasAlCatalogo() {
        val program = StudentProgram(
            "p3", "perfil", "Sistemas", StudyMode.DAY, null, ProgramStatus.ACTIVE, null, null, Instant.EPOCH, Instant.EPOCH,
            universityId = "uni", facultyId = "fcys", academicProgramId = "sist",
        )
        assertEquals(program, program.toEntity().toDomain())
    }
}
