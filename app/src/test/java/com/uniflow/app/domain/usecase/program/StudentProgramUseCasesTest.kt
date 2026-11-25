package com.uniflow.app.domain.usecase.program

import com.uniflow.app.domain.common.IdGenerator
import com.uniflow.app.domain.model.DayShift
import com.uniflow.app.domain.model.ProgramStatus
import com.uniflow.app.domain.model.StudentProfile
import com.uniflow.app.domain.model.StudyMode
import com.uniflow.app.testing.FakeStudentProfileRepository
import com.uniflow.app.testing.FakeStudentProgramRepository
import com.uniflow.app.testing.FakeUserPreferencesRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class StudentProgramUseCasesTest {

    private val t0 = Instant.parse("2026-11-24T12:00:00Z")
    private val t1 = Instant.parse("2026-11-25T12:00:00Z")
    private val profile = StudentProfile("perfil-1", "Estudiante", t0, t0)
    private val profiles = FakeStudentProfileRepository(profile)
    private val programs = FakeStudentProgramRepository()
    private val preferences = FakeUserPreferencesRepository()
    private var nextId = 0
    private val ids = IdGenerator { "prog-${++nextId}" }

    private fun create(clock: Clock = Clock.fixed(t0, ZoneOffset.UTC)) =
        CreateStudentProgramUseCase(profiles, programs, preferences, ids, clock)

    private val later = Clock.fixed(t1, ZoneOffset.UTC)

    @Test
    fun crear_asociaAlPerfilRecortaElNombreYQuedaActivo() = runTest {
        val result = create()(ProgramInput("  Ingeniería Civil  ", StudyMode.EVENING, LocalDate.of(2026, 3, 1)))

        val program = (result as ProgramResult.Success).program
        assertEquals("prog-1", program.id)
        assertEquals("perfil-1", program.studentId)
        assertEquals("Ingeniería Civil", program.customProgramName)
        assertEquals(StudyMode.EVENING, program.studyMode)
        assertEquals(ProgramStatus.ACTIVE, program.status)
        assertEquals(t0, program.createdAt)
        assertEquals(t0, program.updatedAt)
        assertEquals(program, programs.getProgram("prog-1"))
    }

    @Test
    fun crear_conNombreVacio_esInvalidoYNoGuarda() = runTest {
        val result = create()(ProgramInput("   ", StudyMode.DAY))

        assertEquals(ProgramResult.Invalid(setOf(ProgramValidationError.NAME_REQUIRED)), result)
        assertTrue(programs.programs.value.isEmpty())
    }

    @Test
    fun crear_conFinAnteriorAlInicio_esInvalido() = runTest {
        val input = ProgramInput("Derecho", StudyMode.DAY, LocalDate.of(2027, 1, 1), LocalDate.of(2026, 1, 1))

        assertEquals(
            ProgramResult.Invalid(setOf(ProgramValidationError.END_DATE_BEFORE_START_DATE)),
            create()(input),
        )
    }

    @Test
    fun crear_conInicioYFinIguales_esValido() = runTest {
        val day = LocalDate.of(2026, 6, 1)
        assertTrue(create()(ProgramInput("Curso", StudyMode.DAY, day, day)) is ProgramResult.Success)
    }

    @Test
    fun crear_diurnaConHorario_loConserva() = runTest {
        val input = ProgramInput("Medicina", StudyMode.DAY, dayShift = DayShift.MORNING_AND_AFTERNOON)
        val program = (create()(input) as ProgramResult.Success).program
        assertEquals(DayShift.MORNING_AND_AFTERNOON, program.dayShift)
    }

    @Test
    fun horarioDiurno_seDescartaEnOtraModalidad() = runTest {
        val created = (create()(ProgramInput("Derecho", StudyMode.SATURDAY, dayShift = DayShift.MORNING)) as ProgramResult.Success).program
        assertEquals(null, created.dayShift)

        create()(ProgramInput("Ingeniería", StudyMode.DAY, dayShift = DayShift.AFTERNOON))
        val edited = (UpdateStudentProgramUseCase(programs, later)("prog-2", ProgramInput("Ingeniería", StudyMode.ONLINE, dayShift = DayShift.AFTERNOON)) as ProgramResult.Success).program
        assertEquals(null, edited.dayShift)
        assertEquals(null, programs.getProgram("prog-2")?.dayShift)
    }

    @Test
    fun crear_sinPerfil_noGuarda() = runTest {
        profiles.profile.value = null

        assertEquals(ProgramResult.ProfileMissing, create()(ProgramInput("Medicina", StudyMode.DAY)))
        assertTrue(programs.programs.value.isEmpty())
    }

    @Test
    fun variosProgramas_sonIndependientes() = runTest {
        create()(ProgramInput("Ingeniería", StudyMode.DAY))
        create()(ProgramInput("Administración", StudyMode.SATURDAY))

        val active = ObserveStudentProgramsUseCase(profiles, programs)(ProgramStatus.ACTIVE).first()
        assertEquals(listOf("Ingeniería", "Administración"), active.map { it.customProgramName })
        assertEquals(listOf(StudyMode.DAY, StudyMode.SATURDAY), active.map { it.studyMode })
    }

    @Test
    fun editar_actualizaDatosDescriptivosSinTocarIdentidadNiEstado() = runTest {
        create()(ProgramInput("Ingeniería", StudyMode.DAY))
        SetStudentProgramStatusUseCase(programs, later).archive("prog-1")

        val result = UpdateStudentProgramUseCase(programs, later)(
            "prog-1",
            ProgramInput("Ingeniería Industrial", StudyMode.ONLINE, expectedEndDate = LocalDate.of(2030, 12, 1)),
        )

        val updated = (result as ProgramResult.Success).program
        assertEquals("Ingeniería Industrial", updated.customProgramName)
        assertEquals(StudyMode.ONLINE, updated.studyMode)
        assertEquals("perfil-1", updated.studentId)
        assertEquals(ProgramStatus.ARCHIVED, updated.status)
        assertEquals(t0, updated.createdAt)
        assertEquals(t1, updated.updatedAt)
    }

    @Test
    fun editar_programaInexistente_devuelveNotFound() = runTest {
        assertEquals(
            ProgramResult.NotFound,
            UpdateStudentProgramUseCase(programs, later)("no-existe", ProgramInput("X", StudyMode.DAY)),
        )
    }

    @Test
    fun editar_conDatosInvalidos_noModificaElPrograma() = runTest {
        create()(ProgramInput("Ingeniería", StudyMode.DAY))
        val before = programs.getProgram("prog-1")

        val result = UpdateStudentProgramUseCase(programs, later)("prog-1", ProgramInput("", StudyMode.DAY))

        assertTrue(result is ProgramResult.Invalid)
        assertEquals(before, programs.getProgram("prog-1"))
    }

    @Test
    fun archivarYRestaurar_conservanElProgramaYSusDatos() = runTest {
        create()(ProgramInput("Arquitectura", StudyMode.HYBRID, LocalDate.of(2025, 2, 1)))
        val original = programs.getProgram("prog-1")!!
        val statusUseCase = SetStudentProgramStatusUseCase(programs, later)
        val observe = ObserveStudentProgramsUseCase(profiles, programs)

        val archived = (statusUseCase.archive("prog-1") as ProgramResult.Success).program
        assertEquals(ProgramStatus.ARCHIVED, archived.status)
        assertEquals(original.copy(status = ProgramStatus.ARCHIVED, updatedAt = t1), archived)
        assertTrue(observe(ProgramStatus.ACTIVE).first().isEmpty())
        assertEquals(listOf(archived), observe(ProgramStatus.ARCHIVED).first())

        val restored = (statusUseCase.restore("prog-1") as ProgramResult.Success).program
        assertEquals(original.copy(updatedAt = t1), restored)
    }

    @Test
    fun archivarDosVeces_noModificaLaFechaDeActualizacion() = runTest {
        create()(ProgramInput("Arquitectura", StudyMode.DAY))
        SetStudentProgramStatusUseCase(programs, later).archive("prog-1")

        val evenLater = Clock.fixed(Instant.parse("2026-12-01T00:00:00Z"), ZoneOffset.UTC)
        val result = SetStudentProgramStatusUseCase(programs, evenLater).archive("prog-1")

        assertEquals(t1, (result as ProgramResult.Success).program.updatedAt)
    }

    @Test
    fun archivar_programaInexistente_devuelveNotFound() = runTest {
        assertEquals(ProgramResult.NotFound, SetStudentProgramStatusUseCase(programs, later).archive("x"))
    }

    @Test
    fun observar_sinPerfil_devuelveListaVacia() = runTest {
        profiles.profile.value = null
        assertTrue(ObserveStudentProgramsUseCase(profiles, programs)(ProgramStatus.ACTIVE).first().isEmpty())
    }
}
