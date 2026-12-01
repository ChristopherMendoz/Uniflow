package com.uniflow.app.feature.programs

import com.uniflow.app.domain.usecase.curriculum.CurriculumPlanState
import com.uniflow.app.domain.usecase.progress.ObserveProgramsProgressUseCase
import kotlinx.coroutines.flow.flowOf
import androidx.lifecycle.SavedStateHandle
import com.uniflow.app.domain.model.ProgramStatus
import com.uniflow.app.domain.model.StudentProfile
import com.uniflow.app.domain.model.StudyMode
import com.uniflow.app.domain.usecase.program.CreateStudentProgramUseCase
import com.uniflow.app.domain.usecase.program.ObserveActiveProgramUseCase
import com.uniflow.app.domain.usecase.program.ObserveStudentProgramsUseCase
import com.uniflow.app.domain.usecase.program.ProgramInput
import com.uniflow.app.domain.usecase.program.SetStudentProgramStatusUseCase
import com.uniflow.app.feature.programs.list.ProgramListContent
import com.uniflow.app.feature.programs.list.ProgramListViewModel
import com.uniflow.app.testing.FakeStudentProfileRepository
import com.uniflow.app.testing.FakeStudentProgramRepository
import com.uniflow.app.testing.FakeUserPreferencesRepository
import com.uniflow.app.testing.MainDispatcherRule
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

class ProgramListViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val profiles = FakeStudentProfileRepository(StudentProfile("perfil-1", "Ana", Instant.EPOCH, Instant.EPOCH))
    private val programs = FakeStudentProgramRepository()
    private var nextId = 0
    private val clock = Clock.systemUTC()
    private val preferences = FakeUserPreferencesRepository()
    private val create = CreateStudentProgramUseCase(profiles, programs, preferences, { "prog-${++nextId}" }, clock)

    private fun TestScope.viewModel(handle: SavedStateHandle = SavedStateHandle()): ProgramListViewModel {
        val vm = ProgramListViewModel(
            ObserveStudentProgramsUseCase(profiles, programs),
            SetStudentProgramStatusUseCase(programs, clock),
            ObserveActiveProgramUseCase(profiles, programs, preferences),
            handle,
            // Sin planes: el avance no es lo que se prueba aquí.
            ObserveProgramsProgressUseCase { flowOf(CurriculumPlanState.NoCurriculum(it)) },
        )
        // uiState se comparte mientras hay suscriptores, como en la pantalla.
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        return vm
    }

    private fun ProgramListViewModel.names() =
        (uiState.value.content as ProgramListContent.Loaded).programs.map { it.customProgramName }

    @Test
    fun sinProgramas_muestraListaVaciaDeActivos() = runTest {
        val vm = viewModel()
        assertEquals(ProgramStatus.ACTIVE, vm.uiState.value.filter)
        assertEquals(ProgramListContent.Loaded(emptyList()), vm.uiState.value.content)
    }

    @Test
    fun muestraLosProgramasActivosYSeActualiza() = runTest {
        create(ProgramInput("Ingeniería", StudyMode.DAY))
        val vm = viewModel()
        assertEquals(listOf("Ingeniería"), vm.names())

        create(ProgramInput("Derecho", StudyMode.SATURDAY))
        assertEquals(listOf("Ingeniería", "Derecho"), vm.names())
    }

    @Test
    fun cambiarDePestana_muestraArchivadosYSeConservaTrasRecrear() = runTest {
        create(ProgramInput("Ingeniería", StudyMode.DAY))
        create(ProgramInput("Derecho", StudyMode.SATURDAY))
        SetStudentProgramStatusUseCase(programs, clock).archive("prog-2")
        val handle = SavedStateHandle()
        val vm = viewModel(handle)

        vm.onFilterChange(ProgramStatus.ARCHIVED)
        assertEquals(ProgramStatus.ARCHIVED, vm.uiState.value.filter)
        assertEquals(listOf("Derecho"), vm.names())

        // Un ViewModel nuevo con el mismo estado guardado vuelve a la misma pestaña.
        assertEquals(ProgramStatus.ARCHIVED, viewModel(handle).uiState.value.filter)
    }

    @Test
    fun restaurar_devuelveElProgramaAActivos() = runTest {
        create(ProgramInput("Derecho", StudyMode.SATURDAY))
        SetStudentProgramStatusUseCase(programs, clock).archive("prog-1")
        val vm = viewModel()
        vm.onFilterChange(ProgramStatus.ARCHIVED)

        vm.restore("prog-1")

        assertEquals(emptyList<String>(), vm.names())
        vm.onFilterChange(ProgramStatus.ACTIVE)
        assertEquals(listOf("Derecho"), vm.names())
        assertFalse(vm.restoreFailed.value)
    }

    @Test
    fun falloAlRestaurar_seInformaUnaVez() = runTest {
        create(ProgramInput("Derecho", StudyMode.SATURDAY))
        val vm = viewModel()
        programs.failure = IOException("sin espacio")

        vm.restore("prog-1")
        assertTrue(vm.restoreFailed.value)

        vm.onRestoreFailureShown()
        assertFalse(vm.restoreFailed.value)
    }

    @Test
    fun errorAlLeer_muestraErrorYReintentarRecupera() = runTest {
        programs.failure = IOException("base no disponible")
        val vm = viewModel()
        assertEquals(ProgramListContent.Error, vm.uiState.value.content)

        programs.failure = null
        create(ProgramInput("Ingeniería", StudyMode.DAY))
        vm.retry()
        assertEquals(listOf("Ingeniería"), vm.names())
    }
}
