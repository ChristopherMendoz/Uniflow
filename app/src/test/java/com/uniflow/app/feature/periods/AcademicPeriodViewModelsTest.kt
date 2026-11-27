package com.uniflow.app.feature.periods

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.domain.common.DeleteOutcome
import com.uniflow.app.domain.model.AcademicPeriod
import com.uniflow.app.domain.model.AcademicPeriodStatus
import com.uniflow.app.domain.model.PeriodType
import com.uniflow.app.domain.repository.AcademicPeriodRepository
import com.uniflow.app.domain.usecase.period.AcademicPeriodInput
import com.uniflow.app.domain.usecase.period.AcademicPeriodResult
import com.uniflow.app.feature.periods.form.AcademicPeriodFormViewModel
import com.uniflow.app.feature.periods.form.PeriodFormFailure
import com.uniflow.app.feature.periods.form.PeriodFormLoad
import com.uniflow.app.feature.periods.list.AcademicPeriodListViewModel
import com.uniflow.app.feature.periods.list.PeriodListUiState
import com.uniflow.app.feature.periods.navigation.AcademicPeriodFormRoute
import com.uniflow.app.testing.CurriculumTestEnvironment
import com.uniflow.app.testing.MainDispatcherRule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class AcademicPeriodViewModelsTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var env: CurriculumTestEnvironment

    @Before
    fun setUp() = runTest {
        env = CurriculumTestEnvironment()
        env.createProfileAndProgram("prog")
        env.createProfileAndProgram("prog2", name = "Otra carrera")
        env.selectProgram("prog")
    }

    @After
    fun tearDown() {
        mainDispatcherRule.cancelViewModels()
        env.close()
    }

    /** Room emite desde sus hilos: se espera con límite al primer valor que cumpla [predicate]. */
    private suspend fun <T> StateFlow<T>.await(predicate: (T) -> Boolean): T =
        withContext(Dispatchers.Default) { withTimeout(5_000) { first(predicate) } }

    private suspend fun create(name: String, program: String = "prog", status: AcademicPeriodStatus = AcademicPeriodStatus.PLANNED): AcademicPeriod =
        (env.createAcademicPeriod(program, AcademicPeriodInput(name, PeriodType.SEMESTER, status = status)) as AcademicPeriodResult.Success).value

    // ---- Lista ----

    private fun TestScope.list(): AcademicPeriodListViewModel {
        val vm = mainDispatcherRule.track(AcademicPeriodListViewModel(env.observeAcademicPeriods, env.setAcademicPeriodStatus))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        return vm
    }

    @Test
    fun lista_agrupaPorEstado_enCursoPrimero_ySoloDelProgramaActual() = runTest {
        create("Planificado")
        create("Actual", status = AcademicPeriodStatus.IN_PROGRESS)
        create("Viejo", status = AcademicPeriodStatus.CLOSED)
        create("De otro programa", program = "prog2")

        val content = list().uiState.await { it is PeriodListUiState.Content && it.sections.size == 3 } as PeriodListUiState.Content
        assertEquals("prog", content.programId)
        assertEquals(
            listOf(AcademicPeriodStatus.IN_PROGRESS, AcademicPeriodStatus.PLANNED, AcademicPeriodStatus.CLOSED),
            content.sections.map { it.status },
        )
        assertEquals(listOf("Actual", "Planificado", "Viejo"), content.sections.flatMap { s -> s.periods.map { it.name } })
    }

    @Test
    fun lista_sinPeriodos_yaSinProgramaActual() = runTest {
        val vm = list()
        assertEquals(PeriodListUiState.Content("prog", emptyList()), vm.uiState.await { it is PeriodListUiState.Content })

        env.preferences.setActiveProgramId(null)
        assertEquals(PeriodListUiState.NoActiveProgram, vm.uiState.await { it == PeriodListUiState.NoActiveProgram })
    }

    @Test
    fun lista_accionRapida_iniciaCierraYReabre() = runTest {
        val period = create("2026 – I")
        val vm = list()

        suspend fun current() = (vm.uiState.value as PeriodListUiState.Content).sections.single().periods.single()
        suspend fun awaitStatus(status: AcademicPeriodStatus) =
            vm.uiState.await { (it as? PeriodListUiState.Content)?.sections?.singleOrNull()?.status == status }

        awaitStatus(AcademicPeriodStatus.PLANNED)
        vm.applyQuickAction(current())
        awaitStatus(AcademicPeriodStatus.IN_PROGRESS)
        vm.actions.await { !it.isBusy }
        vm.applyQuickAction(current())
        awaitStatus(AcademicPeriodStatus.CLOSED)
        vm.actions.await { !it.isBusy }
        vm.applyQuickAction(current())
        awaitStatus(AcademicPeriodStatus.IN_PROGRESS)
        assertFalse(vm.actions.await { !it.isBusy }.failed)
        assertEquals(period.id, current().id)
    }

    // ---- Formulario ----

    private fun form(periodId: String? = null, program: String = "prog") = mainDispatcherRule.track(AcademicPeriodFormViewModel(
        env.getAcademicPeriod,
        env.createAcademicPeriod,
        env.updateAcademicPeriod,
        env.deleteAcademicPeriod,
        env.countPlannedInPeriod,
        env.countScheduleBlocks,
        SavedStateHandle(mapOf(AcademicPeriodFormRoute.ARG_PROGRAM_ID to program, AcademicPeriodFormRoute.ARG_PERIOD_ID to periodId)),
    ))

    @Test
    fun formulario_nuevo_muestraErrores_yLuegoGuarda() = runTest {
        create("2026 – I")
        val vm = form()

        vm.onSave()
        assertTrue(vm.uiState.await { !it.isSaving && it.nameRequired }.nameRequired)

        vm.onNameChange("2026 – i")
        vm.onStartDateChange(LocalDate.of(2026, 6, 30))
        vm.onEndDateChange(LocalDate.of(2026, 2, 2))
        vm.onSave()
        val errors = vm.uiState.await { !it.isSaving && it.nameDuplicate }
        assertTrue(errors.endDateBeforeStart)
        assertFalse(errors.finished)

        vm.onNameChange("2026 – II")
        vm.onEndDateChange(null)
        vm.onPeriodTypeChange(PeriodType.QUADRIMESTER)
        vm.onStatusChange(AcademicPeriodStatus.IN_PROGRESS)
        vm.onSave()
        assertTrue(vm.uiState.await { it.finished }.finished)

        val saved = env.periods.getPeriods("prog").single { it.name == "2026 – II" }
        assertEquals(PeriodType.QUADRIMESTER, saved.periodType)
        assertEquals(AcademicPeriodStatus.IN_PROGRESS, saved.status)
        assertEquals(LocalDate.of(2026, 6, 30), saved.startDate)
    }

    @Test
    fun formulario_edicion_cargaDetectaCambiosYGuarda() = runTest {
        val period = create("2026 – I")
        val vm = form(period.id)

        val loaded = vm.uiState.await { it.load == PeriodFormLoad.READY }
        assertEquals("2026 – I", loaded.fields.name)
        assertFalse(loaded.hasUnsavedChanges)

        vm.onStatusChange(AcademicPeriodStatus.CLOSED)
        assertTrue(vm.uiState.value.hasUnsavedChanges)
        vm.onSave()
        vm.uiState.await { it.finished }
        assertEquals(AcademicPeriodStatus.CLOSED, env.periods.getPeriod(period.id)?.status)
    }

    @Test
    fun formulario_periodoDeOtroPrograma_seTrataComoInexistente() = runTest {
        val foreign = create("Ajeno", program = "prog2")
        assertEquals(PeriodFormLoad.NOT_FOUND, form(foreign.id, program = "prog").uiState.await { it.load != PeriodFormLoad.LOADING }.load)
        assertEquals(PeriodFormLoad.NOT_FOUND, form("no-existe").uiState.await { it.load != PeriodFormLoad.LOADING }.load)
    }

    @Test
    fun formulario_eliminar() = runTest {
        val period = create("2026 – I")
        val vm = form(period.id)
        vm.uiState.await { it.load == PeriodFormLoad.READY }

        vm.onDelete()
        vm.uiState.await { it.finished }
        assertTrue(env.periods.getPeriods("prog").isEmpty())
    }

    @Test
    fun formulario_eliminarBloqueado_noCierraYLoExplica() = runTest {
        val blocking = CurriculumTestEnvironment(wrapPeriods = { real ->
            object : AcademicPeriodRepository by real {
                override suspend fun deletePeriod(id: String) = DeleteOutcome.BLOCKED
            }
        })
        try {
            blocking.createProfileAndProgram("prog")
            val period = (blocking.createAcademicPeriod("prog", AcademicPeriodInput("2026 – I", PeriodType.SEMESTER)) as AcademicPeriodResult.Success).value
            val vm = mainDispatcherRule.track(AcademicPeriodFormViewModel(
                blocking.getAcademicPeriod, blocking.createAcademicPeriod, blocking.updateAcademicPeriod, blocking.deleteAcademicPeriod, blocking.countPlannedInPeriod, blocking.countScheduleBlocks,
                SavedStateHandle(mapOf(AcademicPeriodFormRoute.ARG_PROGRAM_ID to "prog", AcademicPeriodFormRoute.ARG_PERIOD_ID to period.id)),
            ))
            vm.uiState.await { it.load == PeriodFormLoad.READY }

            vm.onDelete()
            val state = vm.uiState.await { !it.isSaving && it.failure != null }
            assertEquals(PeriodFormFailure.DELETE_BLOCKED, state.failure)
            assertFalse(state.finished)
            vm.dismissFailure()
            assertEquals(null, vm.uiState.value.failure)
        } finally {
            mainDispatcherRule.cancelViewModels()
            blocking.close()
        }
    }

    @Test
    fun formulario_restauraLoEscritoTrasRecrearElProceso() = runTest {
        val handle = SavedStateHandle(mapOf(AcademicPeriodFormRoute.ARG_PROGRAM_ID to "prog"))
        val first = mainDispatcherRule.track(AcademicPeriodFormViewModel(env.getAcademicPeriod, env.createAcademicPeriod, env.updateAcademicPeriod, env.deleteAcademicPeriod, env.countPlannedInPeriod, env.countScheduleBlocks, handle))
        first.onNameChange("Borrador")
        first.onStatusChange(AcademicPeriodStatus.CLOSED)

        val restored = mainDispatcherRule.track(AcademicPeriodFormViewModel(env.getAcademicPeriod, env.createAcademicPeriod, env.updateAcademicPeriod, env.deleteAcademicPeriod, env.countPlannedInPeriod, env.countScheduleBlocks, handle))
        assertEquals("Borrador", restored.uiState.value.fields.name)
        assertEquals(AcademicPeriodStatus.CLOSED, restored.uiState.value.fields.status)
        assertTrue(restored.uiState.value.hasUnsavedChanges)
    }
}
