package com.uniflow.app.feature.programs

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import com.uniflow.app.domain.model.ProgramStatus
import com.uniflow.app.domain.model.StudentProgram
import com.uniflow.app.domain.model.StudyMode
import com.uniflow.app.feature.programs.form.ProgramFormActions
import com.uniflow.app.feature.programs.form.ProgramFormContent
import com.uniflow.app.feature.programs.form.ProgramFormFields
import com.uniflow.app.feature.programs.form.ProgramFormLoad
import com.uniflow.app.feature.programs.form.ProgramFormUiState
import com.uniflow.app.feature.programs.list.ProgramListContent
import com.uniflow.app.feature.programs.list.ProgramListUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class ProgramScreensContentTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun string(id: Int, vararg args: Any) = composeRule.activity.getString(id, *args)

    private fun program(id: String, name: String, status: ProgramStatus) = StudentProgram(
        id = id, studentId = "p", customProgramName = name, studyMode = StudyMode.SATURDAY, status = status,
        startDate = null, expectedEndDate = null, createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH,
    )

    // ---- Lista ----

    private fun showList(state: ProgramListUiState, events: MutableList<String> = mutableListOf()) {
        composeRule.setContent {
            UniFlowTheme {
                ProgramListContent(
                    state = state,
                    onBack = { events += "back" },
                    onFilterChange = { events += "filter:$it" },
                    onAddProgram = { events += "add" },
                    onOpenProgram = { events += "open:$it" },
                    onRestore = { events += "restore:$it" },
                    onRetry = { events += "retry" },
                )
            }
        }
    }

    @Test
    fun lista_vaciaDeActivos_explicaYOfreceAnadir() {
        val events = mutableListOf<String>()
        showList(ProgramListUiState(content = ProgramListContent.Loaded(emptyList())), events)

        composeRule.onNodeWithText(string(R.string.programs_empty_active_title)).assertExists()
        // Una sola acción para crear: la del estado vacío (sin botón flotante duplicado).
        composeRule.onAllNodes(hasText(string(R.string.programs_add))).fetchSemanticsNodes().let { assertEquals(1, it.size) }
        composeRule.onNodeWithText(string(R.string.programs_add)).performClick()
        composeRule.onNodeWithContentDescription(string(R.string.action_back)).performClick()
        assertEquals(listOf("add", "back"), events)
    }

    @Test
    fun lista_vaciaDeArchivados_noOfreceCrear() {
        showList(ProgramListUiState(filter = ProgramStatus.ARCHIVED, content = ProgramListContent.Loaded(emptyList())))
        composeRule.onNodeWithText(string(R.string.programs_empty_archived_title)).assertExists()
        composeRule.onNodeWithText(string(R.string.programs_add)).assertDoesNotExist()
        composeRule.onNodeWithText(string(R.string.programs_tab_archived)).assertIsSelected()
    }

    @Test
    fun lista_conProgramas_abreAlPulsarYCambiaDePestana() {
        val events = mutableListOf<String>()
        showList(ProgramListUiState(content = ProgramListContent.Loaded(listOf(program("1", "Ingeniería", ProgramStatus.ACTIVE)))), events)

        composeRule.onNodeWithText(string(R.string.study_mode_saturday)).assertExists()
        // Con programas, la acción de crear es el botón flotante.
        composeRule.onNodeWithText(string(R.string.programs_add)).assertExists()
        composeRule.onNodeWithText(string(R.string.programs_restore)).assertDoesNotExist()
        composeRule.onNodeWithText("Ingeniería").performClick()
        composeRule.onNodeWithText(string(R.string.programs_tab_archived)).performClick()
        assertEquals(listOf("open:1", "filter:ARCHIVED"), events)
    }

    @Test
    fun lista_archivados_ofreceRestaurar() {
        val events = mutableListOf<String>()
        showList(
            ProgramListUiState(filter = ProgramStatus.ARCHIVED, content = ProgramListContent.Loaded(listOf(program("9", "Derecho", ProgramStatus.ARCHIVED)))),
            events,
        )
        composeRule.onNodeWithText(string(R.string.programs_restore)).performClick()
        assertEquals(listOf("restore:9"), events)
    }

    @Test
    fun lista_error_permiteReintentar() {
        val events = mutableListOf<String>()
        showList(ProgramListUiState(content = ProgramListContent.Error), events)
        composeRule.onNodeWithText(string(R.string.state_retry)).performClick()
        assertEquals(listOf("retry"), events)
    }

    // ---- Formulario ----

    private fun showForm(initial: ProgramFormUiState, events: MutableList<String> = mutableListOf()) {
        composeRule.setContent {
            var state by remember { mutableStateOf(initial) }
            UniFlowTheme {
                ProgramFormContent(
                    state = state,
                    onClose = { events += "close" },
                    actions = ProgramFormActions(
                        onNameChange = { state = state.copy(fields = state.fields.copy(name = it), hasUnsavedChanges = true) },
                        onStudyModeChange = { state = state.copy(fields = state.fields.copy(studyMode = it), hasUnsavedChanges = true) },
                        onSave = { events += "save" },
                        onArchive = { events += "archive" },
                    ),
                )
            }
        }
    }

    private fun pressBack() = composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }

    @Test
    fun formulario_sinCambios_atrasCierraSinPreguntar() {
        val events = mutableListOf<String>()
        showForm(ProgramFormUiState(isEdit = false, load = ProgramFormLoad.READY), events)
        composeRule.onNodeWithContentDescription(string(R.string.action_back)).performClick()
        assertEquals(listOf("close"), events)
    }

    @Test
    fun formulario_conCambios_atrasPideConfirmacion() {
        val events = mutableListOf<String>()
        showForm(ProgramFormUiState(isEdit = false, load = ProgramFormLoad.READY, hasUnsavedChanges = true), events)

        pressBack()
        composeRule.onNodeWithText(string(R.string.program_form_discard_dialog_title)).assertExists()
        composeRule.onNodeWithText(string(R.string.program_form_keep_editing)).performClick()
        composeRule.onNodeWithText(string(R.string.program_form_discard_dialog_title)).assertDoesNotExist()
        assertEquals(emptyList<String>(), events)

        composeRule.onNodeWithContentDescription(string(R.string.action_back)).performClick()
        composeRule.onNodeWithText(string(R.string.program_form_discard_confirm)).performClick()
        assertEquals(listOf("close"), events)
    }

    @Test
    fun formulario_errores_apareceJuntoASusCampos() {
        showForm(ProgramFormUiState(isEdit = false, load = ProgramFormLoad.READY, nameRequired = true, studyModeRequired = true, endDateBeforeStart = true))

        val nameError = string(R.string.program_form_name_required)
        composeRule.onNode(hasSetTextAction() and SemanticsMatcher.expectValue(SemanticsProperties.Error, nameError)).assertExists()
        composeRule.onNodeWithText(string(R.string.program_form_mode_required)).performScrollTo().assertExists()
        composeRule.onNodeWithText(string(R.string.program_form_end_before_start)).performScrollTo().assertExists()
    }

    @Test
    fun formulario_horarioSoloConModalidadDiurna() {
        showForm(ProgramFormUiState(isEdit = false, load = ProgramFormLoad.READY))
        composeRule.onNodeWithText(string(R.string.program_form_shift_label)).assertDoesNotExist()

        composeRule.onNodeWithText(string(R.string.study_mode_day)).performScrollTo().performClick()
        composeRule.onNodeWithText(string(R.string.study_mode_day)).assertIsSelected()
        composeRule.onNodeWithText(string(R.string.program_form_shift_label)).performScrollTo().assertExists()
        composeRule.onNodeWithText(string(R.string.day_shift_morning_afternoon)).performScrollTo().assertExists()
    }

    @Test
    fun formulario_archivarPideConfirmacion() {
        val events = mutableListOf<String>()
        showForm(
            ProgramFormUiState(isEdit = true, load = ProgramFormLoad.READY, fields = ProgramFormFields("Ingeniería", StudyMode.DAY)),
            events,
        )
        composeRule.onNodeWithText(string(R.string.program_form_archive)).performScrollTo().performClick()
        composeRule.onNodeWithText(string(R.string.program_form_archive_dialog_title)).assertExists()
        assertEquals(emptyList<String>(), events)

        composeRule.onNodeWithText(string(R.string.program_form_archive_confirm)).performClick()
        assertEquals(listOf("archive"), events)
    }

    @Test
    fun formulario_programaArchivado_noOfreceArchivar() {
        showForm(ProgramFormUiState(isEdit = true, load = ProgramFormLoad.READY, isArchived = true))
        composeRule.onNodeWithText(string(R.string.program_form_archived_notice)).assertExists()
        composeRule.onNodeWithText(string(R.string.program_form_archive)).assertDoesNotExist()
    }
}
