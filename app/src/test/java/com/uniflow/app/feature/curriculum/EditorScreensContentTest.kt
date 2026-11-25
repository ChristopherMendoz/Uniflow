package com.uniflow.app.feature.curriculum

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import com.uniflow.app.domain.model.PeriodType
import com.uniflow.app.domain.usecase.curriculum.BlockReason
import com.uniflow.app.domain.usecase.curriculum.CurriculumValidationError
import com.uniflow.app.feature.curriculum.editor.CurriculumEditorContent
import com.uniflow.app.feature.curriculum.editor.DeleteTarget
import com.uniflow.app.feature.curriculum.editor.EditorActions
import com.uniflow.app.feature.curriculum.editor.EditorDialogs
import com.uniflow.app.feature.curriculum.editor.EditorMessage
import com.uniflow.app.feature.curriculum.editor.EditorUiState
import com.uniflow.app.feature.curriculum.editor.PeriodFormState
import com.uniflow.app.feature.curriculum.plan.CurriculumPlanUi
import com.uniflow.app.feature.curriculum.plan.PlanSectionUi
import com.uniflow.app.feature.curriculum.plan.SubjectRowUi
import com.uniflow.app.feature.curriculum.subjectform.PeriodOption
import com.uniflow.app.feature.curriculum.subjectform.SubjectFormActions
import com.uniflow.app.feature.curriculum.subjectform.SubjectFormContent
import com.uniflow.app.feature.curriculum.subjectform.SubjectFormFields
import com.uniflow.app.feature.curriculum.subjectform.SubjectFormLoad
import com.uniflow.app.feature.curriculum.subjectform.SubjectFormUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EditorScreensContentTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun string(id: Int, vararg args: Any) = composeRule.activity.getString(id, *args)

    private val plan = CurriculumPlanUi(
        "Sistemas", "Pensum", "Personal",
        listOf(
            PlanSectionUi("Semestre 1", 4, false, listOf(SubjectRowUi("a", "Programación I", "INF-101", 4, 0), SubjectRowUi("b", "Matemática I", null, null, 0)), periodId = "p1", periodType = PeriodType.SEMESTER),
            PlanSectionUi("Semestre 2", 0, false, emptyList(), periodId = "p2", periodType = PeriodType.SEMESTER),
        ),
        versionId = "v", isEditable = true,
    )

    private fun showEditor(dialogs: EditorDialogs = EditorDialogs(), events: MutableList<String> = mutableListOf()) {
        composeRule.setContent {
            UniFlowTheme {
                CurriculumEditorContent(
                    state = EditorUiState.Content(plan),
                    dialogs = dialogs,
                    actions = EditorActions(
                        onMovePeriod = { id, d -> events += "movePeriod:$id:$d" },
                        onMoveSubject = { id, d -> events += "moveSubject:$id:$d" },
                        onEditSubject = { events += "edit:$it" },
                        onEditPeriod = { events += "editPeriod:$it" },
                        onAddSubject = { events += "add:$it" },
                        onRequestDelete = { events += "delete:$it" },
                        onConfirmDelete = { events += "confirm" },
                        onSavePeriod = { events += "savePeriod" },
                    ),
                )
            }
        }
    }

    @Test
    fun editor_accionesAccesiblesConNombreYLimitesDeOrden() {
        val events = mutableListOf<String>()
        showEditor(events = events)

        composeRule.onNode(hasText("Semestre 1") and isHeading()).assertExists()
        // El primer período no puede subir; el primero de la lista de asignaturas tampoco.
        composeRule.onNodeWithContentDescription(string(R.string.editor_move_up, "Semestre 1")).assertIsNotEnabled()
        composeRule.onNodeWithContentDescription(string(R.string.editor_move_up, "Programación I")).assertIsNotEnabled()
        composeRule.onNodeWithContentDescription(string(R.string.editor_move_down, "Semestre 1")).performClick()
        composeRule.onNodeWithContentDescription(string(R.string.editor_move_up, "Matemática I")).performClick()
        composeRule.onNodeWithText("Programación I").performClick()
        composeRule.onNodeWithContentDescription(string(R.string.editor_delete, "Matemática I")).performClick()

        assertEquals(
            listOf("movePeriod:p1:1", "moveSubject:b:-1", "edit:a", "delete:${DeleteTarget.Subject("b", "Matemática I")}"),
            events,
        )
    }

    @Test
    fun editor_confirmacionDeBorradoYBloqueoExplicado() {
        val events = mutableListOf<String>()
        showEditor(EditorDialogs(pendingDelete = DeleteTarget.Subject("b", "Matemática I")), events)
        composeRule.onNodeWithText(string(R.string.editor_delete_subject_message, "Matemática I")).assertExists()
        composeRule.onNodeWithText(string(R.string.editor_delete_confirm)).performClick()
        assertEquals(listOf("confirm"), events)
    }

    @Test
    fun editor_bloqueo_indicaLasAsignaturasQueLoImpiden() {
        showEditor(EditorDialogs(message = EditorMessage.Blocked(BlockReason.SUBJECT_IS_REQUIRED, listOf("Programación I", "Programación II"))))
        composeRule.onNodeWithText(string(R.string.editor_blocked_subject_required, "Programación I, Programación II")).assertExists()
    }

    @Test
    fun editor_formularioDePeriodo_errorJuntoAlCampoYEliminarDesdeLaEdicion() {
        val events = mutableListOf<String>()
        showEditor(EditorDialogs(periodForm = PeriodFormState("p2", "", PeriodType.YEAR, nameRequired = true)), events)
        val message = string(R.string.editor_period_name_required)
        composeRule.onNode(hasSetTextAction() and SemanticsMatcher.expectValue(SemanticsProperties.Error, message)).assertExists()
        composeRule.onNodeWithText(string(R.string.period_type_year)).assertExists()
        composeRule.onNodeWithText(string(R.string.editor_delete_confirm)).performClick()
        assertEquals(listOf("delete:${DeleteTarget.Period("p2", "")}"), events)
    }

    @Test
    fun formularioAsignatura_erroresJuntoACadaCampo() {
        composeRule.setContent {
            UniFlowTheme {
                SubjectFormContent(
                    state = SubjectFormUiState(
                        isEdit = false,
                        load = SubjectFormLoad.READY,
                        fields = SubjectFormFields(name = "", credits = "x"),
                        periods = listOf(PeriodOption("p1", "Semestre 1"), PeriodOption(null, null)),
                        errors = setOf(CurriculumValidationError.SUBJECT_NAME_REQUIRED, CurriculumValidationError.CREDITS_INVALID),
                    ),
                    onClose = {},
                    actions = SubjectFormActions(),
                )
            }
        }
        composeRule.onNodeWithText(string(R.string.subject_form_name_required)).assertExists()
        composeRule.onNodeWithText(string(R.string.subject_form_credits_invalid)).assertExists()
        composeRule.onNodeWithText(string(R.string.plan_unplaced_section)).performScrollTo().assertExists()
    }

    @Test
    fun formularioAsignatura_conCambios_atrasPideConfirmacion() {
        val closes = mutableListOf<String>()
        composeRule.setContent {
            UniFlowTheme {
                SubjectFormContent(
                    state = SubjectFormUiState(isEdit = true, load = SubjectFormLoad.READY, hasUnsavedChanges = true),
                    onClose = { closes += "close" },
                    actions = SubjectFormActions(),
                )
            }
        }
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.onNodeWithText(string(R.string.program_form_discard_dialog_title)).assertExists()
        composeRule.onNodeWithText(string(R.string.program_form_discard_confirm)).performClick()
        assertEquals(listOf("close"), closes)
    }
}
