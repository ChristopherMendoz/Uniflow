package com.uniflow.app.feature.programs

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import com.uniflow.app.domain.model.ActiveProgramState
import com.uniflow.app.domain.model.ProgramStatus
import com.uniflow.app.domain.model.StudentProgram
import com.uniflow.app.domain.model.StudyMode
import com.uniflow.app.feature.home.HomeActions
import com.uniflow.app.domain.usecase.progress.ProgramProgress
import com.uniflow.app.domain.usecase.progress.ProgressState
import com.uniflow.app.feature.home.HomeContent
import com.uniflow.app.feature.home.HomeProgramContent
import com.uniflow.app.feature.home.HomeUiState
import com.uniflow.app.feature.programs.picker.ActiveProgramPickerContent
import com.uniflow.app.feature.programs.picker.PickerActionState
import com.uniflow.app.feature.programs.picker.PickerContent
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class ActiveProgramScreensContentTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun string(id: Int, vararg args: Any) = composeRule.activity.getString(id, *args)

    private fun program(id: String, name: String) = StudentProgram(
        id = id, studentId = "p", customProgramName = name, studyMode = StudyMode.SATURDAY, status = ProgramStatus.ACTIVE,
        startDate = null, expectedEndDate = null, createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH,
    )

    private fun showHome(state: ActiveProgramState, events: MutableList<String>) {
        composeRule.setContent {
            UniFlowTheme {
                HomeContent(
                    state = HomeUiState("Ana", HomeProgramContent.Loaded(state)),
                    actions = HomeActions(
                        onOpenPrograms = { events += "programs" },
                        onChooseProgram = { events += "choose" },
                        onAddProgram = { events += "add" },
                        onOpenPeriods = { events += "periods" },
                        onOpenEligibility = { events += "eligibility" },
                    ),
                )
            }
        }
    }

    @Test
    fun inicio_conProgramaActual_loMuestraYPermiteCambiarlo() {
        val events = mutableListOf<String>()
        showHome(ActiveProgramState.Selected(program("1", "Ingeniería")), events)

        composeRule.onNodeWithText(string(R.string.home_greeting, "Ana")).assertExists()
        composeRule.onNodeWithText("Ingeniería").assertExists()
        composeRule.onNodeWithText(string(R.string.home_open_eligibility)).performScrollTo().performClick()
        composeRule.onNodeWithText(string(R.string.home_open_periods)).performScrollTo().performClick()
        composeRule.onNodeWithText(string(R.string.home_change_program)).performScrollTo().performClick()
        // «Mis programas» y Ajustes pasaron a la pestaña «Más» (#4).
        assertEquals(listOf("eligibility", "periods", "choose"), events)
    }

    @Test
    fun inicio_muestraElAvancePorAsignaturas_conSuCriterio() {
        composeRule.setContent {
            UniFlowTheme {
                HomeContent(
                    state = HomeUiState(
                        "Ana",
                        HomeProgramContent.Loaded(ActiveProgramState.Selected(program("1", "Ingeniería"))),
                        ProgressState.Ready(ProgramProgress(totalSubjects = 56, approved = 12, inProgress = 5, toRetake = 1, pending = 38)),
                    ),
                    actions = HomeActions(),
                )
            }
        }
        composeRule.onNodeWithText(composeRule.activity.resources.getQuantityString(R.plurals.home_progress_summary, 56, 21, 12, 56)).assertExists()
        // Cifras del anillo (#4): aprobadas, en curso y por cursar (pendientes más las que hay que repetir).
        composeRule.onNodeWithText(string(R.string.home_stat_in_progress)).assertExists()
        composeRule.onNodeWithText("39").assertExists()
        composeRule.onNodeWithText(composeRule.activity.resources.getQuantityString(R.plurals.home_stat_to_retake, 1, 1)).assertExists()
        composeRule.onNodeWithText(string(R.string.home_progress_criterion)).assertExists()
    }

    @Test
    fun inicio_sinPlan_indicaQueNoHayAvance() {
        composeRule.setContent {
            UniFlowTheme {
                HomeContent(
                    state = HomeUiState("Ana", HomeProgramContent.Loaded(ActiveProgramState.Selected(program("1", "Ingeniería"))), ProgressState.NoCurriculum),
                    actions = HomeActions(),
                )
            }
        }
        composeRule.onNodeWithText(string(R.string.home_progress_no_plan)).assertExists()
    }

    @Test
    fun inicio_programaArchivado_explicaYPideElegir() {
        val events = mutableListOf<String>()
        showHome(ActiveProgramState.NeedsSelection(ActiveProgramState.Reason.ARCHIVED), events)

        composeRule.onNodeWithText(string(R.string.home_needs_selection_archived)).assertExists()
        composeRule.onNodeWithText(string(R.string.home_choose_program)).performClick()
        assertEquals(listOf("choose"), events)
    }

    @Test
    fun inicio_sinProgramas_ofreceAnadir() {
        val events = mutableListOf<String>()
        showHome(ActiveProgramState.NoActivePrograms, events)

        composeRule.onNodeWithText(string(R.string.home_no_programs_title)).assertExists()
        composeRule.onNodeWithText(string(R.string.programs_add)).performClick()
        assertEquals(listOf("add"), events)
    }

    @Test
    fun selector_marcaElActualYEligeOtro() {
        val events = mutableListOf<String>()
        composeRule.setContent {
            UniFlowTheme {
                ActiveProgramPickerContent(
                    content = PickerContent.Loaded(listOf(program("1", "Ingeniería"), program("2", "Derecho")), currentId = "1"),
                    actionState = PickerActionState(),
                    onClose = { events += "close" },
                    onSelect = { events += "select:$it" },
                    onAddProgram = {},
                    onRetry = {},
                )
            }
        }
        val current = string(R.string.picker_current)
        composeRule.onNode(hasText("Ingeniería") and SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, current))
            .assertIsSelected()
        composeRule.onNode(hasText("Derecho")).assertIsNotSelected().performClick()
        // Pulsar el actual no cambia nada: solo cierra.
        composeRule.onNode(hasText("Ingeniería")).performClick()
        assertEquals(listOf("select:2", "close"), events)
    }

    @Test
    fun selector_falloAlElegir_seMuestra() {
        composeRule.setContent {
            UniFlowTheme {
                ActiveProgramPickerContent(
                    content = PickerContent.Loaded(listOf(program("1", "Ingeniería")), currentId = null),
                    actionState = PickerActionState(selectFailed = true),
                    onClose = {}, onSelect = {}, onAddProgram = {}, onRetry = {},
                )
            }
        }
        composeRule.onNodeWithText(string(R.string.picker_select_failed)).assertExists()
    }
}
