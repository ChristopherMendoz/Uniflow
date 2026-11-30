package com.uniflow.app.feature.curriculum

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.domain.model.StudentCurriculum
import com.uniflow.app.domain.repository.StudentCurriculumRepository
import com.uniflow.app.feature.curriculum.plan.CurriculumPlanUiState
import com.uniflow.app.feature.curriculum.plan.CurriculumPlanViewModel
import com.uniflow.app.testing.CurriculumTestEnvironment
import com.uniflow.app.testing.MainDispatcherRule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CurriculumPlanViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private var failReads = false
    private val env = CurriculumTestEnvironment { real ->
        object : StudentCurriculumRepository by real {
            override fun observeActive(studentProgramId: String): Flow<StudentCurriculum?> =
                if (failReads) flow { throw IllegalStateException("base no disponible") } else real.observeActive(studentProgramId)
        }
    }

    @After
    fun tearDown() {
        mainDispatcherRule.cancelViewModels()
        env.close()
    }

    private fun TestScope.viewModel(): CurriculumPlanViewModel {
        val vm = mainDispatcherRule.track(CurriculumPlanViewModel(env.observePlan, env.createAndAdopt, env.observeProgramPeriods, env.registerAttemptsInBulk, env.catalogAvailability))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        return vm
    }

    /** Room emite desde sus propios hilos: se espera (con límite) al primer estado que cumpla [predicate]. */
    private suspend fun CurriculumPlanViewModel.awaitState(predicate: (CurriculumPlanUiState) -> Boolean): CurriculumPlanUiState =
        withContext(Dispatchers.Default) { withTimeout(5_000) { uiState.first(predicate) } }

    private suspend fun CurriculumPlanViewModel.awaitLoaded() = awaitState { it != CurriculumPlanUiState.Loading }

    @Test
    fun sinProgramaActual() = runTest {
        assertEquals(CurriculumPlanUiState.NoActiveProgram, viewModel().awaitLoaded())
    }

    @Test
    fun sinPensum_crearUnoPersonalMuestraElPlanVacio() = runTest {
        env.createProfileAndProgram(name = "Ingeniería de Sistemas")
        env.selectProgram("prog")
        val vm = viewModel()
        assertEquals(CurriculumPlanUiState.NoCurriculum("prog", "Ingeniería de Sistemas"), vm.awaitLoaded())

        vm.createPersonalCurriculum(fallbackName = "Plan de estudios", versionLabel = "Personal")

        val content = vm.awaitState { it is CurriculumPlanUiState.Content } as CurriculumPlanUiState.Content
        assertEquals("Ingeniería de Sistemas", content.plan.curriculumName)
        assertEquals("Personal", content.plan.versionLabel)
        assertTrue(content.plan.isEmpty)
        assertFalse(vm.actionState.value.isCreating)
    }

    @Test
    fun sinPensum_ofreceElCatalogoSoloSiTieneDatos() = runTest {
        env.createProfileAndProgram()
        env.selectProgram("prog")
        val vm = viewModel()
        assertEquals(false, (vm.awaitState { it is CurriculumPlanUiState.NoCurriculum } as CurriculumPlanUiState.NoCurriculum).catalogAvailable)
        env.installTestCatalog()
        vm.awaitState { (it as? CurriculumPlanUiState.NoCurriculum)?.catalogAvailable == true }
    }

    @Test
    fun conAsignaturas_muestraElContenidoYSeActualiza() = runTest {
        env.createProfileAndProgram()
        env.selectProgram("prog")
        val version = env.adoptEmptyCurriculum()
        val vm = viewModel()
        vm.awaitLoaded()
        val s1 = env.period(version, "Semestre 1")
        env.subject(version, s1, "Programación I")

        val content = vm.awaitState { (it as? CurriculumPlanUiState.Content)?.plan?.isEmpty == false } as CurriculumPlanUiState.Content
        assertEquals(listOf("Semestre 1"), content.plan.sections.map { it.periodName })
        assertEquals(listOf("Programación I"), content.plan.sections[0].subjects.map { it.name })
    }

    @Test
    fun errorAlLeer_permiteReintentar() = runTest {
        env.createProfileAndProgram()
        env.selectProgram("prog")
        failReads = true
        val vm = viewModel()
        assertEquals(CurriculumPlanUiState.Error, vm.awaitLoaded())

        failReads = false
        vm.retry()
        assertTrue(vm.awaitState { it is CurriculumPlanUiState.NoCurriculum } is CurriculumPlanUiState.NoCurriculum)
    }
}
