package com.uniflow.app.feature.records

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import com.uniflow.app.domain.model.AttemptStatus
import com.uniflow.app.domain.model.CurriculumOrigin
import com.uniflow.app.domain.model.CurriculumSubject
import com.uniflow.app.domain.model.PlacedSubject
import com.uniflow.app.domain.model.Subject
import com.uniflow.app.domain.usecase.curriculum.CurriculumSubjectDetail
import com.uniflow.app.feature.curriculum.subject.AttemptRowUi
import com.uniflow.app.feature.curriculum.subject.RegisterBlock
import com.uniflow.app.feature.curriculum.subject.SubjectDetailContent
import com.uniflow.app.feature.curriculum.subject.SubjectDetailUiState
import com.uniflow.app.feature.curriculum.subject.SubjectHistoryUi
import com.uniflow.app.feature.records.form.AttemptFormActions
import com.uniflow.app.feature.records.form.AttemptFormContent
import com.uniflow.app.feature.records.form.AttemptFormFields
import com.uniflow.app.feature.records.form.AttemptFormLoad
import com.uniflow.app.feature.records.form.AttemptFormUiState
import com.uniflow.app.feature.records.form.PeriodOptionUi
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AttemptScreensContentTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun string(id: Int, vararg args: Any) = composeRule.activity.getString(id, *args)

    private val detail = CurriculumSubjectDetail(
        programId = "prog",
        subject = PlacedSubject(
            CurriculumSubject("cs", "v", "s", null, 1, null, null),
            Subject("s", CurriculumOrigin.CUSTOM, "prog", null, "Programación", null, 4),
        ),
        period = null,
        requirementAlternatives = emptyList(),
        equivalentNames = emptyList(),
    )

    private fun showDetail(history: SubjectHistoryUi, events: MutableList<String> = mutableListOf()) {
        composeRule.setContent {
            UniFlowTheme {
                SubjectDetailContent(
                    state = SubjectDetailUiState.Content(detail, history),
                    onBack = {},
                    onRetry = {},
                    onOpenAttempt = { program, subject, attempt -> events += "$program/$subject/$attempt" },
                )
            }
        }
    }

    @Test
    fun detalle_pendiente_permiteRegistrar() {
        val events = mutableListOf<String>()
        showDetail(SubjectHistoryUi(), events)

        composeRule.onNodeWithText(string(R.string.subject_history_pending)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.subject_history_register)).performScrollTo().performClick()
        assertEquals(listOf("prog/s/null"), events)
    }

    @Test
    fun detalle_conIntentos_muestraEstadoConTextoEIcono_yExplicaElBloqueo() {
        val events = mutableListOf<String>()
        showDetail(
            SubjectHistoryUi(
                currentStatus = AttemptStatus.IN_PROGRESS,
                attempts = listOf(
                    AttemptRowUi("a1", 1, AttemptStatus.FAILED, "2025 – II", "Faltó el proyecto"),
                    AttemptRowUi("a2", 2, AttemptStatus.IN_PROGRESS, null, null),
                ),
                registerBlock = RegisterBlock.IN_PROGRESS,
            ),
            events,
        )

        // Estado comunicado con texto (el icono va dentro del mismo nodo accesible).
        composeRule.onNodeWithContentDescription(string(R.string.attempt_status_failed)).assertExists()
        composeRule.onNodeWithText(string(R.string.subject_history_register)).assertIsNotEnabled()
        composeRule.onNodeWithText(string(R.string.subject_history_blocked_in_progress)).assertExists()
        composeRule.onNodeWithText(string(R.string.subject_history_period, "2025 – II")).assertExists()
        composeRule.onNodeWithText("Faltó el proyecto").assertExists()
        composeRule.onNodeWithText(string(R.string.subject_history_attempt, 1)).performScrollTo().performClick()
        assertEquals(listOf("prog/s/a1"), events)
    }

    // ---- Formulario ----

    private fun showForm(state: AttemptFormUiState, events: MutableList<String> = mutableListOf()) {
        composeRule.setContent {
            UniFlowTheme {
                AttemptFormContent(
                    state = state,
                    onClose = { events += "close" },
                    actions = AttemptFormActions(
                        onStatusChange = { events += "status:$it" },
                        onPeriodChange = { events += "period:$it" },
                        onSave = { events += "save" },
                        onDelete = { events += "delete" },
                    ),
                )
            }
        }
    }

    @Test
    fun formulario_eligeResultadoYPeriodo_yGuarda() {
        val events = mutableListOf<String>()
        showForm(
            AttemptFormUiState(
                isEdit = false,
                load = AttemptFormLoad.READY,
                subjectName = "Programación",
                attemptNumber = 2,
                periodOptions = listOf(PeriodOptionUi("p1", "2026 – I")),
                fields = AttemptFormFields(AttemptStatus.IN_PROGRESS, "p1"),
            ),
            events,
        )

        composeRule.onNodeWithText(string(R.string.subject_history_attempt, 2)).assertExists()
        composeRule.onNodeWithText("2026 – I").assertIsSelected()
        composeRule.onNodeWithContentDescription(string(R.string.attempt_status_passed)).performScrollTo().performClick()
        composeRule.onNodeWithText(string(R.string.attempt_form_no_period)).performScrollTo().performClick()
        composeRule.onNodeWithText(string(R.string.attempt_form_delete)).assertDoesNotExist()
        composeRule.onNodeWithText(string(R.string.program_form_save)).performScrollTo().performClick()
        assertEquals(listOf("status:${AttemptStatus.PASSED}", "period:null", "save"), events)
    }

    @Test
    fun formulario_intentoAnterior_explicaLasOpcionesYErrores() {
        showForm(
            AttemptFormUiState(
                isEdit = true,
                load = AttemptFormLoad.READY,
                subjectName = "Programación",
                statusOptions = listOf(AttemptStatus.FAILED, AttemptStatus.WITHDRAWN),
                fields = AttemptFormFields(AttemptStatus.FAILED),
                periodError = true,
            ),
        )
        composeRule.onNodeWithText(string(R.string.attempt_form_result_previous_hint)).assertExists()
        composeRule.onNodeWithContentDescription(string(R.string.attempt_status_passed)).assertDoesNotExist()
        composeRule.onNodeWithText(string(R.string.attempt_form_period_invalid)).assertExists()
        composeRule.onNodeWithText(string(R.string.attempt_form_no_periods_yet)).assertExists()
    }

    @Test
    fun formulario_eliminarPideConfirmacion() {
        val events = mutableListOf<String>()
        showForm(
            AttemptFormUiState(isEdit = true, load = AttemptFormLoad.READY, subjectName = "Programación", attemptNumber = 3, canDelete = true),
            events,
        )
        composeRule.onNodeWithText(string(R.string.attempt_form_delete)).performScrollTo().performClick()
        composeRule.onNodeWithText(string(R.string.attempt_form_delete_message, 3)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.editor_delete_confirm)).performClick()
        assertEquals(listOf("delete"), events)
    }

    @Test
    fun formulario_bloqueado_explicaPorQue() {
        showForm(AttemptFormUiState(isEdit = false, load = AttemptFormLoad.BLOCKED))
        composeRule.onNodeWithText(string(R.string.attempt_form_blocked_title)).assertIsDisplayed()
    }
}
