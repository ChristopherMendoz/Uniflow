package com.uniflow.app.feature.eligibility

import androidx.activity.ComponentActivity
import androidx.lifecycle.SavedStateHandle
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import com.uniflow.app.domain.academicengine.Eligibility
import com.uniflow.app.domain.model.AttemptStatus
import com.uniflow.app.domain.model.RequirementKind
import com.uniflow.app.domain.usecase.eligibility.ObserveEligibilityUseCase
import com.uniflow.app.domain.usecase.record.AttemptInput
import com.uniflow.app.testing.CurriculumTestEnvironment
import com.uniflow.app.testing.MainDispatcherRule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EligibilityTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var env: CurriculumTestEnvironment

    @Before
    fun setUp() = runTest {
        env = CurriculumTestEnvironment()
        env.createProfileAndProgram("prog")
        env.selectProgram("prog")
    }

    @After
    fun tearDown() {
        mainDispatcherRule.cancelViewModels()
        env.close()
    }

    private suspend fun <T> Flow<T>.await(predicate: (T) -> Boolean): T =
        withContext(Dispatchers.Default) { withTimeout(5_000) { first(predicate) } }

    private fun TestScope.vm(handle: SavedStateHandle = SavedStateHandle()): EligibilityViewModel {
        val vm = mainDispatcherRule.track(EligibilityViewModel(ObserveEligibilityUseCase(env.observePlan, env.records, env.requirements), handle))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        return vm
    }

    private suspend fun EligibilityViewModel.content(predicate: (EligibilityUiState.Content) -> Boolean = { true }) =
        uiState.await { it is EligibilityUiState.Content && predicate(it) } as EligibilityUiState.Content

    // ---- ViewModel ----

    @Test
    fun clasificaFiltraYExplicaLosBloqueos() = runTest {
        val version = env.adoptEmptyCurriculum("prog")
        val s1 = env.period(version, "Semestre 1")
        val s2 = env.period(version, "Semestre 2")
        val prog1 = env.subject(version, s1, "Programación I", "INF-101")
        val math = env.subject(version, s1, "Matemática I")
        val prog2 = env.subject(version, s2, "Programación II")
        env.requirement(prog2, prog1 to RequirementKind.PASSED, math to RequirementKind.TAKEN)
        env.registerAttempt("prog", env.curricula.getPlacedSubject(prog1)!!.subject.id, AttemptInput(status = AttemptStatus.FAILED))
        env.registerAttempt("prog", env.curricula.getPlacedSubject(math)!!.subject.id, AttemptInput(status = AttemptStatus.IN_PROGRESS))

        val vm = vm()
        val available = vm.content { it.counts[Eligibility.IN_PROGRESS] == 1 }
        assertEquals(Eligibility.AVAILABLE, available.filter)
        assertEquals(mapOf(Eligibility.AVAILABLE to 1, Eligibility.BLOCKED to 1, Eligibility.IN_PROGRESS to 1, Eligibility.APPROVED to 0), available.counts)
        val retake = available.rows.single()
        assertEquals("Programación I", retake.name)
        assertEquals("Semestre 1", retake.periodName)
        assertEquals("Disponible para repetir: se indica su último resultado", AttemptStatus.FAILED, retake.ownStatus)

        vm.onFilterChange(Eligibility.BLOCKED)
        val blocked = vm.content { it.filter == Eligibility.BLOCKED }.rows.single()
        assertEquals("Programación II", blocked.name)
        assertEquals(
            listOf(
                MissingConditionUi(RequirementKind.PASSED, "Programación I", AttemptStatus.FAILED, false),
                MissingConditionUi(RequirementKind.TAKEN, "Matemática I", AttemptStatus.IN_PROGRESS, true),
            ),
            blocked.missing,
        )
    }

    @Test
    fun elFiltroSobreviveALaRecreacion_ySinPlanLoIndica() = runTest {
        val handle = SavedStateHandle()
        vm(handle).onFilterChange(Eligibility.APPROVED)
        assertEquals(EligibilityUiState.NoCurriculum, vm(handle).uiState.await { it != EligibilityUiState.Loading })

        env.adoptEmptyCurriculum("prog")
        assertEquals(Eligibility.APPROVED, vm(handle).content().filter)
    }

    // ---- Pantalla ----

    @Test
    fun pantalla_muestraPestanasConContadorYExplicacion() {
        val events = mutableListOf<String>()
        composeRule.setContent {
            UniFlowTheme {
                EligibilityContent(
                    state = EligibilityUiState.Content(
                        filter = Eligibility.BLOCKED,
                        counts = mapOf(Eligibility.AVAILABLE to 3, Eligibility.BLOCKED to 1, Eligibility.IN_PROGRESS to 0, Eligibility.APPROVED to 2),
                        rows = listOf(
                            EligibilityRowUi(
                                "c2", "Programación II", null, "Semestre 2", Eligibility.BLOCKED, null,
                                missing = listOf(MissingConditionUi(RequirementKind.PASSED, "Programación I", AttemptStatus.FAILED, false)),
                                alternativeCount = 2,
                            ),
                        ),
                    ),
                    onBack = {},
                    onFilterChange = { events += "filter:$it" },
                    onOpenSubject = { events += "open:$it" },
                    onRetry = {},
                )
            }
        }
        val res = composeRule.activity
        composeRule.onNodeWithText(res.getString(R.string.eligibility_tab_blocked, 1)).assertIsSelected()
        // Estado con texto (el icono va dentro del mismo nodo accesible).
        composeRule.onNodeWithContentDescription(res.getString(R.string.eligibility_blocked)).assertExists()
        composeRule.onNodeWithText(res.getString(R.string.eligibility_missing_closest)).assertExists()
        val reason = res.getString(
            R.string.eligibility_need_with_status,
            res.getString(R.string.eligibility_need_passed, "Programación I"),
            res.getString(R.string.attempt_status_failed).lowercase(),
        )
        composeRule.onNodeWithText("• $reason").assertExists()

        composeRule.onNodeWithText(res.getString(R.string.eligibility_tab_available, 3)).performClick()
        composeRule.onNodeWithText("Programación II").performClick()
        assertEquals(listOf("filter:${Eligibility.AVAILABLE}", "open:c2"), events)
    }

    @Test
    fun pantalla_listaVacia_explicaElFiltro() {
        composeRule.setContent {
            UniFlowTheme {
                EligibilityContent(
                    state = EligibilityUiState.Content(Eligibility.IN_PROGRESS, ELIGIBILITY_FILTERS.associateWith { 0 }, emptyList()),
                    onBack = {}, onFilterChange = {}, onOpenSubject = {}, onRetry = {},
                )
            }
        }
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.eligibility_empty_in_progress)).assertExists()
    }
}
