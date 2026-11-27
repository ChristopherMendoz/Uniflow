package com.uniflow.app.feature.curriculum

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import com.uniflow.app.domain.model.RequirementKind.PASSED
import com.uniflow.app.domain.model.RequirementKind.TAKEN
import com.uniflow.app.domain.usecase.curriculum.RequirementError
import com.uniflow.app.feature.curriculum.navigation.SubjectRequirementsRoute
import com.uniflow.app.feature.curriculum.requirements.AlternativeEditorState
import com.uniflow.app.feature.curriculum.requirements.RequirementsActions
import com.uniflow.app.feature.curriculum.requirements.RequirementsDialogs
import com.uniflow.app.feature.curriculum.requirements.RequirementsMessage
import com.uniflow.app.feature.curriculum.requirements.RequirementsUiState
import com.uniflow.app.feature.curriculum.requirements.SubjectRequirementsContent
import com.uniflow.app.feature.curriculum.requirements.SubjectRequirementsViewModel
import com.uniflow.app.testing.CurriculumTestEnvironment
import com.uniflow.app.testing.MainDispatcherRule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RequirementsEditorTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var env: CurriculumTestEnvironment
    private lateinit var version: String
    private val ids = mutableMapOf<String, String>()

    @Before
    fun setUp() = runBlocking {
        env = CurriculumTestEnvironment()
        env.createProfileAndProgram()
        env.selectProgram("prog")
        version = env.adoptEmptyCurriculum()
        val s1 = env.period(version, "S1")
        val s2 = env.period(version, "S2")
        val s3 = env.period(version, "S3")
        ids["intro"] = env.subject(version, s1, "Introducción")
        ids["mate"] = env.subject(version, s1, "Matemática I")
        ids["p1"] = env.subject(version, s2, "Programación I")
        ids["p2"] = env.subject(version, s3, "Programación II")
    }

    @After
    fun tearDown() {
        mainDispatcherRule.cancelViewModels()
        env.close()
    }

    private suspend fun <T> StateFlow<T>.await(predicate: (T) -> Boolean): T =
        withContext(Dispatchers.Default) { withTimeout(5_000) { first(predicate) } }

    private fun TestScope.viewModel(target: String): SubjectRequirementsViewModel {
        val vm = mainDispatcherRule.track(SubjectRequirementsViewModel(
            env.observeSubjectRequirements, env.addRequirement, env.updateRequirement, env.deleteRequirement,
            env.addEquivalence, env.removeEquivalence,
            SavedStateHandle(mapOf(SubjectRequirementsRoute.ARG_ID to ids.getValue(target))),
        ))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        return vm
    }

    private suspend fun SubjectRequirementsViewModel.idle() = dialogs.await { !it.isBusy }
    private suspend fun SubjectRequirementsViewModel.content(predicate: (RequirementsUiState.Content) -> Boolean = { true }) =
        uiState.await { it is RequirementsUiState.Content && predicate(it) } as RequirementsUiState.Content

    @Test
    fun seExpresaAAndBOrCDesdeLaPantalla() = runTest {
        val vm = viewModel("p2")
        vm.content()

        // Opción 1: Programación I aprobada Y Matemática I cursada.
        vm.openNewAlternative()
        vm.toggle(ids.getValue("p1"), PASSED)
        vm.toggle(ids.getValue("mate"), TAKEN)
        vm.saveAlternative()
        vm.idle()
        // Opción 2: Introducción aprobada.
        vm.openNewAlternative()
        vm.toggle(ids.getValue("intro"), PASSED)
        vm.saveAlternative()
        vm.idle()

        val groups = vm.content { it.data.groups.size == 2 }.data.groups
        assertEquals(mapOf(ids.getValue("p1") to PASSED, ids.getValue("mate") to TAKEN), groups[0].conditions.associate { it.requiredCurriculumSubjectId to it.kind })
        assertEquals(listOf(ids.getValue("intro")), groups[1].conditions.map { it.requiredCurriculumSubjectId })
        assertNull(vm.dialogs.value.editor)
    }

    @Test
    fun unCicloSeExplicaYNoSeGuarda() = runTest {
        env.requirement(ids.getValue("p2"), ids.getValue("p1") to PASSED)
        val vm = viewModel("p1")
        vm.content()

        vm.openNewAlternative()
        vm.toggle(ids.getValue("p2"), TAKEN)
        vm.saveAlternative()
        vm.idle()

        val error = vm.dialogs.value.editor!!.errors.single() as RequirementError.Cycle
        assertEquals(listOf("Programación I", "Programación II", "Programación I"), error.pathNames)
        assertTrue(env.requirements.observeGroups(version).first().none { it.targetCurriculumSubjectId == ids.getValue("p1") })
    }

    @Test
    fun opcionVacia_seRechaza_yVolverAPulsarDesmarca() = runTest {
        val vm = viewModel("p2")
        vm.content()
        vm.openNewAlternative()
        vm.toggle(ids.getValue("p1"), PASSED)
        vm.toggle(ids.getValue("p1"), PASSED)
        assertTrue(vm.dialogs.value.editor!!.selections.isEmpty())
        vm.toggle(ids.getValue("p1"), TAKEN)
        vm.toggle(ids.getValue("p1"), PASSED)
        assertEquals(mapOf(ids.getValue("p1") to PASSED), vm.dialogs.value.editor!!.selections)

        vm.toggle(ids.getValue("p1"), PASSED)
        vm.saveAlternative()
        vm.idle()
        assertEquals(listOf(RequirementError.EmptyGroup), vm.dialogs.value.editor!!.errors)
    }

    @Test
    fun guardarConAvisoDePeriodo_ySeEditaYEliminaUnaOpcion() = runTest {
        val vm = viewModel("p1")
        vm.content()
        // Programación II está en un período posterior a Programación I: se guarda con aviso.
        vm.openNewAlternative()
        vm.toggle(ids.getValue("p2"), TAKEN)
        vm.saveAlternative()
        vm.idle()
        assertEquals(RequirementsMessage.Warnings(listOf("Programación II")), vm.dialogs.value.message)
        vm.dismissMessage()

        val group = vm.content { it.data.groups.isNotEmpty() }.data.groups.single()
        vm.openAlternative(group.id)
        assertEquals(mapOf(ids.getValue("p2") to TAKEN), vm.dialogs.value.editor!!.selections)
        vm.toggle(ids.getValue("intro"), PASSED)
        vm.toggle(ids.getValue("p2"), TAKEN)
        vm.saveAlternative()
        vm.idle()
        val updated = vm.content { s -> s.data.groups.single().conditions.map { it.requiredCurriculumSubjectId } == listOf(ids.getValue("intro")) }
        assertEquals(1, updated.data.groups.size)

        vm.requestDeleteAlternative(1, group.id)
        vm.confirmDelete()
        vm.idle()
        assertTrue(vm.content { it.data.groups.isEmpty() }.data.groups.isEmpty())
    }

    @Test
    fun equivalencias_anadirYQuitar() = runTest {
        val vm = viewModel("p2")
        vm.content()
        vm.openEquivalencePicker()
        vm.addEquivalenceWith(ids.getValue("p1"))
        vm.idle()
        val equivalence = vm.content { it.data.equivalences.isNotEmpty() }.data.equivalences.single()
        assertEquals(ids.getValue("p1"), equivalence.equivalentCurriculumSubjectId)

        vm.removeEquivalenceById(equivalence.id)
        vm.idle()
        assertTrue(vm.content { it.data.equivalences.isEmpty() }.data.equivalences.isEmpty())
    }

    // ---- UI ----

    @Test
    fun pantalla_chipsConNombreYCicloExplicado() = runBlocking {
        val data = env.observeSubjectRequirements(ids.getValue("p1")).first()!!
        val toggles = mutableListOf<String>()
        composeRule.setContent {
            UniFlowTheme {
                SubjectRequirementsContent(
                    state = RequirementsUiState.Content(data),
                    dialogs = RequirementsDialogs(
                        editor = AlternativeEditorState(
                            selections = mapOf(ids.getValue("intro") to PASSED),
                            errors = listOf(RequirementError.Cycle(emptyList(), listOf("Programación I", "Programación II", "Programación I"))),
                        ),
                    ),
                    actions = RequirementsActions(onToggle = { id, kind -> toggles += "$id:$kind" }),
                )
            }
        }
        val activity = composeRule.activity
        composeRule.onNodeWithText(
            activity.getString(R.string.requirements_error_cycle, "Programación I → Programación II → Programación I"),
        ).assertExists()
        composeRule.onNodeWithContentDescription(activity.getString(R.string.requirements_kind_passed_for, "Introducción")).assertIsSelected()
        composeRule.onNodeWithContentDescription(activity.getString(R.string.requirements_kind_taken_for, "Matemática I")).performClick()
        assertEquals(listOf("${ids.getValue("mate")}:TAKEN"), toggles)
    }
}
