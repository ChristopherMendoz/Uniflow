package com.uniflow.app.domain.usecase.program

import com.uniflow.app.domain.model.ActiveProgramState
import com.uniflow.app.domain.model.ActiveProgramState.Reason
import com.uniflow.app.domain.model.StudentProfile
import com.uniflow.app.domain.model.StudyMode
import com.uniflow.app.testing.FakeStudentProfileRepository
import com.uniflow.app.testing.FakeStudentProgramRepository
import com.uniflow.app.testing.FakeUserPreferencesRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Clock
import java.time.Instant

class ActiveProgramUseCasesTest {

    private val profile = StudentProfile("perfil-1", "Ana", Instant.EPOCH, Instant.EPOCH)
    private val profiles = FakeStudentProfileRepository(profile)
    private val programs = FakeStudentProgramRepository()
    private val preferences = FakeUserPreferencesRepository()
    private var nextId = 0
    private val clock = Clock.systemUTC()
    private val create = CreateStudentProgramUseCase(profiles, programs, preferences, { "prog-${++nextId}" }, clock)
    private val select = SelectActiveProgramUseCase(profiles, programs, preferences)
    private val setStatus = SetStudentProgramStatusUseCase(programs, clock)
    private val observe = ObserveActiveProgramUseCase(profiles, programs, preferences)

    private suspend fun state() = observe().first()

    @Test
    fun sinProgramas_noHayNadaQueElegir() = runTest {
        assertEquals(ActiveProgramState.NoActivePrograms, state())
    }

    @Test
    fun crearElPrimerPrograma_loMarcaComoActivo() = runTest {
        create(ProgramInput("Ingeniería", StudyMode.DAY))

        assertEquals("prog-1", preferences.state.value.activeProgramId)
        assertEquals("prog-1", (state() as ActiveProgramState.Selected).program.id)
    }

    @Test
    fun crearOtroPrograma_noCambiaElActivo() = runTest {
        create(ProgramInput("Ingeniería", StudyMode.DAY))
        create(ProgramInput("Derecho", StudyMode.SATURDAY))
        assertEquals("prog-1", (state() as ActiveProgramState.Selected).program.id)
    }

    @Test
    fun elegirOtroPrograma_cambiaElActivo() = runTest {
        create(ProgramInput("Ingeniería", StudyMode.DAY))
        create(ProgramInput("Derecho", StudyMode.SATURDAY))

        assertTrue(select("prog-2") is ProgramResult.Success)
        assertEquals("Derecho", (state() as ActiveProgramState.Selected).program.customProgramName)
    }

    @Test
    fun archivarElActivo_pideElegirOtroSinElegirloPorSuCuenta() = runTest {
        create(ProgramInput("Ingeniería", StudyMode.DAY))
        create(ProgramInput("Derecho", StudyMode.SATURDAY))
        setStatus.archive("prog-1")

        assertEquals(ActiveProgramState.NeedsSelection(Reason.ARCHIVED), state())
        assertEquals("La preferencia no se modifica sola", "prog-1", preferences.state.value.activeProgramId)
    }

    @Test
    fun archivarElUnicoPrograma_noHayNadaQueElegir() = runTest {
        create(ProgramInput("Ingeniería", StudyMode.DAY))
        setStatus.archive("prog-1")
        assertEquals(ActiveProgramState.NoActivePrograms, state())
    }

    @Test
    fun programaGuardadoInexistente_pideElegirOtro() = runTest {
        create(ProgramInput("Ingeniería", StudyMode.DAY))
        preferences.state.value = preferences.state.value.copy(activeProgramId = "borrado")
        assertEquals(ActiveProgramState.NeedsSelection(Reason.MISSING), state())
    }

    @Test
    fun programaDeOtroPerfil_seTrataComoInexistente() = runTest {
        create(ProgramInput("Ingeniería", StudyMode.DAY))
        val ajeno = programs.programs.value.getValue("prog-1").copy(id = "ajeno", studentId = "otro-perfil")
        programs.programs.value = programs.programs.value + ("ajeno" to ajeno)

        assertEquals(ProgramResult.NotFound, select("ajeno"))
        preferences.state.value = preferences.state.value.copy(activeProgramId = "ajeno")
        assertEquals(ActiveProgramState.NeedsSelection(Reason.MISSING), state())
    }

    @Test
    fun sinEleccionYConProgramas_pideElegir() = runTest {
        create(ProgramInput("Ingeniería", StudyMode.DAY))
        preferences.state.value = preferences.state.value.copy(activeProgramId = null)
        assertEquals(ActiveProgramState.NeedsSelection(Reason.NONE_SELECTED), state())
    }

    @Test
    fun elegirUnProgramaArchivadoOInexistente_seRechazaSinCambiarLaPreferencia() = runTest {
        create(ProgramInput("Ingeniería", StudyMode.DAY))
        create(ProgramInput("Derecho", StudyMode.SATURDAY))
        setStatus.archive("prog-2")

        assertEquals(ProgramResult.Invalid(setOf(ProgramValidationError.PROGRAM_ARCHIVED)), select("prog-2"))
        assertEquals(ProgramResult.NotFound, select("no-existe"))
        assertEquals("prog-1", preferences.state.value.activeProgramId)
    }

    @Test
    fun restaurarElProgramaGuardado_vuelveASerElActivo() = runTest {
        create(ProgramInput("Ingeniería", StudyMode.DAY))
        create(ProgramInput("Derecho", StudyMode.SATURDAY))
        setStatus.archive("prog-1")
        setStatus.restore("prog-1")
        assertEquals("prog-1", (state() as ActiveProgramState.Selected).program.id)
    }

    @Test
    fun falloAlMarcarElActivo_noAnulaLaCreacion() = runTest {
        preferences.writeFailure = IOException("sin espacio")

        val result = create(ProgramInput("Ingeniería", StudyMode.DAY))

        assertTrue(result is ProgramResult.Success)
        assertEquals(1, programs.programs.value.size)
        assertNull(preferences.state.value.activeProgramId)
        assertEquals(ActiveProgramState.NeedsSelection(Reason.NONE_SELECTED), state())
    }
}
