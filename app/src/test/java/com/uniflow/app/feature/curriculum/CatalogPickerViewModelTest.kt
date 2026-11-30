package com.uniflow.app.feature.curriculum

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.domain.model.CurriculumOrigin
import com.uniflow.app.domain.usecase.curriculum.AdoptionResult
import com.uniflow.app.domain.usecase.curriculum.CurriculumPlanState
import com.uniflow.app.feature.curriculum.catalog.CatalogPickerUiState
import com.uniflow.app.feature.curriculum.catalog.CatalogPickerViewModel
import com.uniflow.app.feature.curriculum.catalog.CatalogStep
import com.uniflow.app.feature.curriculum.navigation.CatalogPickerRoute
import com.uniflow.app.testing.CurriculumTestEnvironment
import com.uniflow.app.testing.MainDispatcherRule
import kotlinx.coroutines.Dispatchers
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

/** Elegir el pensum del catálogo (#22) con Room real y el catálogo **ficticio** de pruebas. */
@RunWith(AndroidJUnit4::class)
class CatalogPickerViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var env: CurriculumTestEnvironment

    @Before
    fun setUp() = runTest {
        env = CurriculumTestEnvironment()
        env.createProfileAndProgram("prog")
        env.selectProgram("prog")
        env.installTestCatalog()
    }

    @After
    fun tearDown() {
        mainDispatcherRule.cancelViewModels()
        env.close()
    }

    private fun TestScope.viewModel(handle: SavedStateHandle = SavedStateHandle(mapOf(CatalogPickerRoute.ARG_PROGRAM_ID to "prog"))): CatalogPickerViewModel {
        val vm = mainDispatcherRule.track(CatalogPickerViewModel(env.browseCatalog, env.adoptCatalogVersion, handle))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        return vm
    }

    /** Room emite desde sus propios hilos: se espera (con límite) al paso [step] ya cargado. */
    private suspend fun CatalogPickerViewModel.awaitStep(step: CatalogStep): CatalogPickerUiState.Content =
        withContext(Dispatchers.Default) {
            withTimeout(5_000) { uiState.first { (it as? CatalogPickerUiState.Content)?.step == step } as CatalogPickerUiState.Content }
        }

    private suspend fun CatalogPickerViewModel.choose(step: CatalogStep, name: String) {
        val state = awaitStep(step)
        onSelect(state.options.first { it.name == name || (name.isEmpty() && it.id == null) })
    }

    @Test
    fun seleccionJerarquica_adoptaLaVersionElegida() = runTest {
        val vm = viewModel()
        vm.choose(CatalogStep.COUNTRY, "País de prueba")
        vm.choose(CatalogStep.UNIVERSITY, "Universidad de Prueba")
        val faculties = vm.awaitStep(CatalogStep.FACULTY)
        assertEquals("«Todas» primero", null, faculties.options.first().id)
        vm.choose(CatalogStep.FACULTY, "Facultad de Ciencias")
        vm.choose(CatalogStep.PROGRAM, "Ingeniería de Prueba")
        val versions = vm.awaitStep(CatalogStep.VERSION)
        assertEquals(listOf("País de prueba", "Universidad de Prueba", "Facultad de Ciencias", "Ingeniería de Prueba"), versions.path.map { it.name })
        val option = versions.options.single()
        assertEquals("Plan de Prueba", option.name)
        assertEquals("2015", option.label)

        vm.onSelect(option)
        assertEquals("xx-up-sis-2015", vm.actions.value.pending?.versionId)
        vm.onConfirm()
        withContext(Dispatchers.Default) { withTimeout(5_000) { vm.actions.first { it.adopted } } }

        val plan = (env.observePlan().first() as CurriculumPlanState.Ready).plan
        assertEquals("xx-up-sis-2015", plan.version.id)
        assertEquals("El pensum adoptado es el del catálogo, sin copia personal", CurriculumOrigin.CATALOG, plan.curriculum.origin)
        assertEquals(4, plan.sections.sumOf { it.subjects.size })
    }

    @Test
    fun todasLasFacultades_yBusquedaSinTildes() = runTest {
        val vm = viewModel()
        vm.choose(CatalogStep.COUNTRY, "País de prueba")
        vm.choose(CatalogStep.UNIVERSITY, "Universidad de Prueba")
        vm.choose(CatalogStep.FACULTY, "")
        val programs = vm.awaitStep(CatalogStep.PROGRAM)
        assertEquals(listOf("Ingeniería de Prueba"), programs.options.map { it.name })

        vm.onQueryChange("ingenieria")
        assertEquals(1, (vm.awaitStep(CatalogStep.PROGRAM)).options.size)
        vm.onQueryChange("medicina")
        withContext(Dispatchers.Default) {
            withTimeout(5_000) { vm.uiState.first { (it as? CatalogPickerUiState.Content)?.options?.isEmpty() == true } }
        }
        val empty = vm.uiState.value as CatalogPickerUiState.Content
        assertTrue("Había opciones: es «sin resultados», no «vacío»", empty.hasOptions)
    }

    @Test
    fun atras_vuelvePasoAPaso_yAlFinalCierra() = runTest {
        val vm = viewModel()
        vm.choose(CatalogStep.COUNTRY, "País de prueba")
        vm.choose(CatalogStep.UNIVERSITY, "Universidad de Prueba")
        vm.awaitStep(CatalogStep.FACULTY)
        assertTrue(vm.onBack())
        vm.awaitStep(CatalogStep.UNIVERSITY)
        assertTrue(vm.onBack())
        vm.awaitStep(CatalogStep.COUNTRY)
        assertFalse("En el primer paso, atrás cierra la pantalla", vm.onBack())
    }

    @Test
    fun laSeleccionSobreviveALaRecreacion() = runTest {
        val handle = SavedStateHandle(mapOf(CatalogPickerRoute.ARG_PROGRAM_ID to "prog"))
        val first = viewModel(handle)
        first.choose(CatalogStep.COUNTRY, "País de prueba")
        first.awaitStep(CatalogStep.UNIVERSITY)
        val restored = viewModel(handle)
        assertEquals(listOf("País de prueba"), restored.awaitStep(CatalogStep.UNIVERSITY).path.map { it.name })
    }

    @Test
    fun soloSeAdoptanVersionesDelCatalogo() = runTest {
        // Un pensum personal no se elige desde el catálogo, aunque se pase su versión.
        val custom = env.adoptEmptyCurriculum("prog")
        assertEquals(AdoptionResult.NotFound, env.adoptCatalogVersion("prog", custom))
        assertTrue(env.adoptCatalogVersion("prog", "xx-up-sis-2015") is AdoptionResult.Success)
    }
}
