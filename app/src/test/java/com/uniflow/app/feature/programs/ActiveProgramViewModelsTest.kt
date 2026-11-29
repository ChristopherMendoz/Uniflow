package com.uniflow.app.feature.programs

import com.uniflow.app.domain.model.ActiveProgramState
import com.uniflow.app.domain.model.StudentProfile
import com.uniflow.app.domain.model.StudyMode
import com.uniflow.app.domain.usecase.curriculum.CurriculumPlanState
import com.uniflow.app.domain.usecase.dashboard.DashboardState
import com.uniflow.app.domain.usecase.dashboard.ObserveDashboardUseCase
import com.uniflow.app.domain.usecase.organization.ReminderSync
import com.uniflow.app.domain.usecase.organization.SetTaskDoneUseCase
import com.uniflow.app.domain.usecase.profile.ObserveStudentProfileUseCase
import com.uniflow.app.domain.usecase.progress.ObserveProgramProgressUseCase
import com.uniflow.app.domain.usecase.program.CreateStudentProgramUseCase
import com.uniflow.app.domain.usecase.program.ObserveActiveProgramUseCase
import com.uniflow.app.domain.usecase.program.ObserveStudentProgramsUseCase
import com.uniflow.app.domain.usecase.program.ProgramInput
import com.uniflow.app.domain.usecase.program.SelectActiveProgramUseCase
import com.uniflow.app.domain.usecase.program.SetStudentProgramStatusUseCase
import com.uniflow.app.feature.home.HomeProgramContent
import com.uniflow.app.feature.home.HomeViewModel
import com.uniflow.app.feature.programs.picker.ActiveProgramPickerViewModel
import com.uniflow.app.feature.programs.picker.PickerContent
import com.uniflow.app.testing.FakeOrganizationRepository
import com.uniflow.app.testing.FakeReminderScheduler
import com.uniflow.app.testing.FakeStudentProfileRepository
import com.uniflow.app.testing.FakeStudentProgramRepository
import com.uniflow.app.testing.FakeUserPreferencesRepository
import com.uniflow.app.testing.MainDispatcherRule
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class ActiveProgramViewModelsTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val profiles = FakeStudentProfileRepository(StudentProfile("perfil-1", "Ana", Instant.EPOCH, Instant.EPOCH))
    private val programs = FakeStudentProgramRepository()
    private val preferences = FakeUserPreferencesRepository()
    private var nextId = 0
    private val clock = Clock.systemUTC()
    private val create = CreateStudentProgramUseCase(profiles, programs, preferences, { "prog-${++nextId}" }, clock)
    private val observeActive = ObserveActiveProgramUseCase(profiles, programs, preferences)
    private val select = SelectActiveProgramUseCase(profiles, programs, preferences)

    private fun TestScope.home(): HomeViewModel {
        // El avance y el panel se prueban aparte (ProgressTest, HomeDashboardTest).
        val organization = FakeOrganizationRepository()
        val setTaskDone = SetTaskDoneUseCase(organization, ReminderSync(FakeReminderScheduler(), organization, preferences, clock, ZoneOffset.UTC), clock)
        val vm = mainDispatcherRule.track(
            HomeViewModel(
                ObserveStudentProfileUseCase(profiles),
                observeActive,
                ObserveProgramProgressUseCase { flowOf(CurriculumPlanState.NoActiveProgram) },
                ObserveDashboardUseCase { flowOf(DashboardState.NoActiveProgram) },
                setTaskDone,
            ),
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        return vm
    }

    private fun TestScope.picker(): ActiveProgramPickerViewModel {
        val vm = ActiveProgramPickerViewModel(ObserveStudentProgramsUseCase(profiles, programs), observeActive, select)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.content.collect {} }
        return vm
    }

    private fun HomeViewModel.programState() = (uiState.value.program as HomeProgramContent.Loaded).state

    // ---- Inicio ----

    @Test
    fun inicio_muestraNombreYProgramaActualYSeActualizaAlCambiarlo() = runTest {
        create(ProgramInput("Ingeniería", StudyMode.DAY))
        create(ProgramInput("Derecho", StudyMode.SATURDAY))
        val vm = home()

        assertEquals("Ana", vm.uiState.value.displayName)
        assertEquals("Ingeniería", (vm.programState() as ActiveProgramState.Selected).program.customProgramName)

        select("prog-2")
        assertEquals("Derecho", (vm.programState() as ActiveProgramState.Selected).program.customProgramName)
    }

    @Test
    fun inicio_programaArchivado_pideElegirOtro() = runTest {
        create(ProgramInput("Ingeniería", StudyMode.DAY))
        create(ProgramInput("Derecho", StudyMode.SATURDAY))
        val vm = home()

        SetStudentProgramStatusUseCase(programs, clock).archive("prog-1")
        assertEquals(ActiveProgramState.NeedsSelection(ActiveProgramState.Reason.ARCHIVED), vm.programState())
    }

    @Test
    fun inicio_errorDeLectura_permiteReintentar() = runTest {
        programs.failure = IOException("base no disponible")
        val vm = home()
        assertEquals(HomeProgramContent.Error, vm.uiState.value.program)

        programs.failure = null
        vm.retry()
        assertEquals(ActiveProgramState.NoActivePrograms, vm.programState())
    }

    // ---- Selector ----

    @Test
    fun selector_listaSoloActivosYMarcaElActual() = runTest {
        create(ProgramInput("Ingeniería", StudyMode.DAY))
        create(ProgramInput("Derecho", StudyMode.SATURDAY))
        create(ProgramInput("Medicina", StudyMode.DAY))
        SetStudentProgramStatusUseCase(programs, clock).archive("prog-3")
        val vm = picker()

        val content = vm.content.value as PickerContent.Loaded
        assertEquals(listOf("prog-1", "prog-2"), content.programs.map { it.id })
        assertEquals("prog-1", content.currentId)
    }

    @Test
    fun selector_elegir_guardaYTermina() = runTest {
        create(ProgramInput("Ingeniería", StudyMode.DAY))
        create(ProgramInput("Derecho", StudyMode.SATURDAY))
        val vm = picker()

        vm.select("prog-2")

        assertTrue(vm.actionState.value.done)
        assertEquals("prog-2", preferences.state.value.activeProgramId)
    }

    @Test
    fun selector_falloAlGuardar_seInformaYNoTermina() = runTest {
        create(ProgramInput("Ingeniería", StudyMode.DAY))
        create(ProgramInput("Derecho", StudyMode.SATURDAY))
        val vm = picker()
        preferences.writeFailure = IOException("sin espacio")

        vm.select("prog-2")

        assertTrue(vm.actionState.value.selectFailed)
        assertFalse(vm.actionState.value.done)
        assertEquals("prog-1", preferences.state.value.activeProgramId)
    }

    @Test
    fun selector_errorDeLectura_permiteReintentar() = runTest {
        programs.failure = IOException("base no disponible")
        val vm = picker()
        assertEquals(PickerContent.Error, vm.content.value)

        programs.failure = null
        vm.retry()
        assertEquals(PickerContent.Loaded(emptyList(), null), vm.content.value)
    }
}
