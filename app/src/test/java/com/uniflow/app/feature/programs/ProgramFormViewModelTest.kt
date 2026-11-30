package com.uniflow.app.feature.programs

import androidx.lifecycle.SavedStateHandle
import com.uniflow.app.domain.model.DayShift
import com.uniflow.app.domain.model.ProgramStatus
import com.uniflow.app.domain.model.StudentProfile
import com.uniflow.app.domain.model.StudyMode
import com.uniflow.app.domain.usecase.program.CreateStudentProgramUseCase
import com.uniflow.app.domain.usecase.program.DeleteStudentProgramUseCase
import com.uniflow.app.domain.usecase.program.GetStudentProgramUseCase
import com.uniflow.app.domain.usecase.program.ProgramInput
import com.uniflow.app.domain.usecase.program.SetStudentProgramStatusUseCase
import com.uniflow.app.domain.usecase.program.UpdateStudentProgramUseCase
import com.uniflow.app.feature.programs.form.ProgramFormFailure
import com.uniflow.app.feature.programs.form.ProgramFormFields
import com.uniflow.app.feature.programs.form.ProgramFormLoad
import com.uniflow.app.feature.programs.form.ProgramFormOutcome
import com.uniflow.app.feature.programs.form.ProgramFormViewModel
import com.uniflow.app.feature.programs.navigation.ProgramFormRoute
import com.uniflow.app.testing.FakeStudentProfileRepository
import com.uniflow.app.testing.FakeStudentProgramRepository
import com.uniflow.app.testing.FakeUserPreferencesRepository
import com.uniflow.app.testing.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.LocalDate

class ProgramFormViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val profiles = FakeStudentProfileRepository(StudentProfile("perfil-1", "Ana", Instant.EPOCH, Instant.EPOCH))
    private val programs = FakeStudentProgramRepository()
    private var nextId = 0
    private val clock = Clock.systemUTC()
    private val preferences = FakeUserPreferencesRepository()
    private val create = CreateStudentProgramUseCase(profiles, programs, preferences, { "prog-${++nextId}" }, clock)

    private fun viewModel(programId: String? = null, handle: SavedStateHandle = handleFor(programId)) = ProgramFormViewModel(
        GetStudentProgramUseCase(programs),
        create,
        UpdateStudentProgramUseCase(programs, clock),
        SetStudentProgramStatusUseCase(programs, clock),
        DeleteStudentProgramUseCase(programs, preferences),
        handle,
    )

    private fun handleFor(programId: String?) =
        SavedStateHandle(if (programId == null) emptyMap() else mapOf(ProgramFormRoute.ARG_PROGRAM_ID to programId))

    // ---- Creación ----

    @Test
    fun crear_formularioVacioSinCambios() {
        val state = viewModel().uiState.value
        assertFalse(state.isEdit)
        assertEquals(ProgramFormLoad.READY, state.load)
        assertEquals(ProgramFormFields(), state.fields)
        assertFalse(state.hasUnsavedChanges)
    }

    @Test
    fun crear_conDatosValidos_guardaYTermina() {
        val vm = viewModel()
        vm.onNameChange("Ingeniería")
        vm.onStudyModeChange(StudyMode.DAY)
        vm.onDayShiftChange(DayShift.MORNING_AND_AFTERNOON)
        vm.onStartDateChange(LocalDate.of(2026, 3, 1))
        vm.onSave()

        val state = vm.uiState.value
        assertEquals(ProgramFormOutcome.SAVED, state.outcome)
        assertFalse(state.hasUnsavedChanges)
        val saved = programs.programs.value.values.single()
        assertEquals("Ingeniería", saved.customProgramName)
        assertEquals(DayShift.MORNING_AND_AFTERNOON, saved.dayShift)
        assertEquals(LocalDate.of(2026, 3, 1), saved.startDate)
    }

    @Test
    fun crear_sinNombreNiModalidad_muestraAmbosErroresYConservaLoEscrito() {
        val vm = viewModel()
        vm.onStartDateChange(LocalDate.of(2026, 3, 1))
        vm.onSave()

        val state = vm.uiState.value
        assertTrue(state.nameRequired)
        assertTrue(state.studyModeRequired)
        assertNull(state.outcome)
        assertEquals(LocalDate.of(2026, 3, 1), state.fields.startDate)
        assertTrue(programs.programs.value.isEmpty())
    }

    @Test
    fun crear_finAnteriorAlInicio_muestraElErrorDeFechas() {
        val vm = viewModel()
        vm.onNameChange("Derecho")
        vm.onStudyModeChange(StudyMode.SATURDAY)
        vm.onStartDateChange(LocalDate.of(2027, 1, 1))
        vm.onExpectedEndDateChange(LocalDate.of(2026, 1, 1))
        vm.onSave()

        assertTrue(vm.uiState.value.endDateBeforeStart)
        assertTrue(programs.programs.value.isEmpty())

        vm.onExpectedEndDateChange(LocalDate.of(2031, 1, 1))
        assertFalse("Editar la fecha limpia el error", vm.uiState.value.endDateBeforeStart)
    }

    @Test
    fun editarCampos_limpiaSusErrores() {
        val vm = viewModel()
        vm.onSave()
        vm.onNameChange("X")
        vm.onStudyModeChange(StudyMode.ONLINE)
        assertFalse(vm.uiState.value.nameRequired)
        assertFalse(vm.uiState.value.studyModeRequired)
    }

    @Test
    fun cambiarDeModalidad_descartaElHorarioDiurno() {
        val vm = viewModel()
        vm.onStudyModeChange(StudyMode.DAY)
        vm.onDayShiftChange(DayShift.AFTERNOON)
        vm.onStudyModeChange(StudyMode.EVENING)
        assertNull(vm.uiState.value.fields.dayShift)
    }

    @Test
    fun cambiosSinGuardar_seDetectanYDesaparecenAlDeshacerlos() {
        val vm = viewModel()
        vm.onNameChange("A")
        assertTrue(vm.uiState.value.hasUnsavedChanges)
        vm.onNameChange("")
        assertFalse(vm.uiState.value.hasUnsavedChanges)
    }

    @Test
    fun falloAlGuardar_informaYConservaLoEscrito() {
        val vm = viewModel()
        vm.onNameChange("Ingeniería")
        vm.onStudyModeChange(StudyMode.DAY)
        programs.failure = IOException("sin espacio")
        vm.onSave()

        assertEquals(ProgramFormFailure.SAVE, vm.uiState.value.failure)
        assertFalse(vm.uiState.value.isSaving)
        assertEquals("Ingeniería", vm.uiState.value.fields.name)
        assertTrue(vm.uiState.value.hasUnsavedChanges)

        programs.failure = null
        vm.onSave()
        assertEquals(ProgramFormOutcome.SAVED, vm.uiState.value.outcome)
    }

    @Test
    fun loEscritoSobreviveALaMuerteDelProceso() {
        val handle = SavedStateHandle()
        viewModel(handle = handle).apply {
            onNameChange("Medicina")
            onStudyModeChange(StudyMode.DAY)
            onDayShiftChange(DayShift.MORNING)
            onExpectedEndDateChange(LocalDate.of(2030, 12, 1))
        }

        val restored = viewModel(handle = handle).uiState.value
        assertEquals(
            ProgramFormFields("Medicina", StudyMode.DAY, DayShift.MORNING, null, LocalDate.of(2030, 12, 1)),
            restored.fields,
        )
        assertTrue(restored.hasUnsavedChanges)
    }

    // ---- Edición ----

    @Test
    fun editar_cargaElProgramaSinCambiosPendientes() = runTest {
        create(ProgramInput("Ingeniería", StudyMode.DAY, LocalDate.of(2024, 3, 1), dayShift = DayShift.MORNING))
        val state = viewModel("prog-1").uiState.value

        assertTrue(state.isEdit)
        assertEquals(ProgramFormLoad.READY, state.load)
        assertEquals(ProgramFormFields("Ingeniería", StudyMode.DAY, DayShift.MORNING, LocalDate.of(2024, 3, 1)), state.fields)
        assertFalse(state.hasUnsavedChanges)
        assertFalse(state.isArchived)
    }

    @Test
    fun editar_guardaLosCambiosSinCrearOtroPrograma() = runTest {
        create(ProgramInput("Ingeniería", StudyMode.DAY))
        val vm = viewModel("prog-1")
        vm.onNameChange("Ingeniería Industrial")
        vm.onSave()

        assertEquals(ProgramFormOutcome.SAVED, vm.uiState.value.outcome)
        assertEquals(1, programs.programs.value.size)
        assertEquals("Ingeniería Industrial", programs.programs.value["prog-1"]?.customProgramName)
    }

    @Test
    fun editar_programaInexistente_muestraNoEncontrado() {
        assertEquals(ProgramFormLoad.NOT_FOUND, viewModel("no-existe").uiState.value.load)
    }

    @Test
    fun editar_errorAlCargar_permiteReintentar() = runTest {
        create(ProgramInput("Ingeniería", StudyMode.DAY))
        programs.failure = IOException("base no disponible")
        val vm = viewModel("prog-1")
        assertEquals(ProgramFormLoad.ERROR, vm.uiState.value.load)

        programs.failure = null
        vm.retryLoad()
        assertEquals(ProgramFormLoad.READY, vm.uiState.value.load)
        assertEquals("Ingeniería", vm.uiState.value.fields.name)
    }

    @Test
    fun archivar_cambiaElEstadoSinBorrarNadaYTermina() = runTest {
        create(ProgramInput("Ingeniería", StudyMode.DAY, LocalDate.of(2024, 3, 1)))
        val vm = viewModel("prog-1")
        vm.onArchive()

        assertEquals(ProgramFormOutcome.ARCHIVED, vm.uiState.value.outcome)
        val program = programs.programs.value["prog-1"]
        assertEquals(ProgramStatus.ARCHIVED, program?.status)
        assertEquals("Ingeniería", program?.customProgramName)
        assertEquals(LocalDate.of(2024, 3, 1), program?.startDate)
    }

    // ---- Eliminación ----

    @Test
    fun eliminar_programaSinPensum_loBorraYOlvidaLaSeleccion() = runTest {
        create(ProgramInput("Creado por error", StudyMode.DAY))
        preferences.setActiveProgramId("prog-1")
        val vm = viewModel("prog-1")
        assertTrue("Sin pensum se ofrece eliminar", vm.uiState.value.canDelete)

        vm.onDelete()

        assertEquals(ProgramFormOutcome.DELETED, vm.uiState.value.outcome)
        assertTrue(programs.programs.value.isEmpty())
        assertNull(preferences.state.value.activeProgramId)
    }

    @Test
    fun eliminar_conPensum_noSeOfrece() = runTest {
        create(ProgramInput("Ingeniería", StudyMode.DAY))
        programs.withCurriculum += "prog-1"
        val vm = viewModel("prog-1")

        assertFalse(vm.uiState.value.canDelete)
        vm.onDelete()
        assertNull(vm.uiState.value.outcome)
        assertEquals(1, programs.programs.value.size)
    }

    @Test
    fun eliminar_conOtrosDatos_seExplicaYNoBorraNada() = runTest {
        create(ProgramInput("Ingeniería", StudyMode.DAY))
        programs.withData += "prog-1"
        val vm = viewModel("prog-1")

        vm.onDelete()

        assertNull(vm.uiState.value.outcome)
        assertEquals(ProgramFormFailure.DELETE_HAS_DATA, vm.uiState.value.failure)
        assertEquals(1, programs.programs.value.size)
    }

    @Test
    fun programaArchivado_seIndicaYNoSeVuelveAArchivar() = runTest {
        create(ProgramInput("Ingeniería", StudyMode.DAY))
        SetStudentProgramStatusUseCase(programs, clock).archive("prog-1")
        val vm = viewModel("prog-1")

        assertTrue(vm.uiState.value.isArchived)
        vm.onArchive()
        assertNull(vm.uiState.value.outcome)
    }

    @Test
    fun falloAlArchivar_seInforma() = runTest {
        create(ProgramInput("Ingeniería", StudyMode.DAY))
        val vm = viewModel("prog-1")
        programs.failure = IOException("sin espacio")
        vm.onArchive()

        assertEquals(ProgramFormFailure.ARCHIVE, vm.uiState.value.failure)
        assertNull(vm.uiState.value.outcome)
    }
}
