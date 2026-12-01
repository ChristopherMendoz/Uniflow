package com.uniflow.app.feature.periods

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import com.uniflow.app.domain.model.AcademicPeriod
import com.uniflow.app.domain.model.AcademicPeriodStatus
import com.uniflow.app.domain.model.PeriodType
import com.uniflow.app.feature.periods.form.AcademicPeriodFormContent
import com.uniflow.app.feature.periods.form.PeriodFormActions
import com.uniflow.app.feature.periods.form.PeriodFormFailure
import com.uniflow.app.feature.periods.form.PeriodFormFields
import com.uniflow.app.feature.periods.form.PeriodFormLoad
import com.uniflow.app.feature.periods.form.PeriodFormUiState
import com.uniflow.app.feature.periods.list.AcademicPeriodListContent
import com.uniflow.app.feature.periods.list.PeriodListActions
import com.uniflow.app.feature.periods.list.PeriodListActionsState
import com.uniflow.app.feature.periods.list.PeriodListUiState
import com.uniflow.app.feature.periods.list.toSections
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class AcademicPeriodScreensContentTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun string(id: Int, vararg args: Any) = composeRule.activity.getString(id, *args)

    private fun period(id: String, name: String, status: AcademicPeriodStatus) =
        AcademicPeriod(id, "prog", name, PeriodType.SEMESTER, null, null, status, Instant.EPOCH, Instant.EPOCH)

    // ---- Lista ----

    private fun showList(state: PeriodListUiState, events: MutableList<String> = mutableListOf(), failed: Boolean = false) {
        composeRule.setContent {
            UniFlowTheme {
                AcademicPeriodListContent(
                    state = state,
                    actionsState = PeriodListActionsState(failed = failed),
                    actions = PeriodListActions(
                        onBack = { events += "back" },
                        onAddPeriod = { events += "add:$it" },
                        onOpenPeriod = { program, id -> events += "open:$program/$id" },
                        onQuickAction = { events += "quick:${it.id}" },
                    ),
                )
            }
        }
    }

    @Test
    fun lista_muestraSeccionesYAcciones() {
        val events = mutableListOf<String>()
        val periods = listOf(
            period("a", "2026 – I", AcademicPeriodStatus.IN_PROGRESS),
            period("b", "2026 – II", AcademicPeriodStatus.PLANNED),
        )
        showList(PeriodListUiState.Content("prog", periods.toSections()), events)

        // El período en curso se destaca arriba y también aparece en el historial (#133).
        composeRule.onNodeWithText(string(R.string.periods_current)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.periods_history)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.period_status_planned)).assertExists()
        composeRule.onNodeWithText(string(R.string.periods_action_close)).performClick()
        composeRule.onNodeWithText(string(R.string.periods_action_start)).performScrollTo().performClick()
        composeRule.onAllNodesWithText("2026 – I").onFirst().performClick()
        composeRule.onNodeWithText(string(R.string.periods_add)).performClick()

        assertEquals(listOf("quick:a", "quick:b", "open:prog/a", "add:prog"), events)
    }

    @Test
    fun lista_vacia_ofreceAnadir() {
        val events = mutableListOf<String>()
        showList(PeriodListUiState.Content("prog", emptyList()), events)

        composeRule.onNodeWithText(string(R.string.periods_empty_title)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.periods_add)).performClick()
        assertEquals(listOf("add:prog"), events)
    }

    @Test
    fun lista_sinProgramaYFalloDeAccion() {
        showList(PeriodListUiState.NoActiveProgram, failed = true)
        composeRule.onNodeWithText(string(R.string.periods_action_failed)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.periods_no_program_title)).assertExists()
    }

    // ---- Formulario ----

    private fun showForm(state: PeriodFormUiState, events: MutableList<String> = mutableListOf()) {
        composeRule.setContent {
            UniFlowTheme {
                AcademicPeriodFormContent(
                    state = state,
                    onClose = { events += "close" },
                    actions = PeriodFormActions(
                        onStatusChange = { events += "status:$it" },
                        onSave = { events += "save" },
                        onDelete = { events += "delete" },
                    ),
                )
            }
        }
    }

    @Test
    fun formulario_muestraErroresYElEstadoElegido() {
        val events = mutableListOf<String>()
        showForm(
            PeriodFormUiState(
                isEdit = false,
                load = PeriodFormLoad.READY,
                fields = PeriodFormFields("2026 – I", status = AcademicPeriodStatus.IN_PROGRESS),
                nameDuplicate = true,
                endDateBeforeStart = true,
            ),
            events,
        )

        composeRule.onNodeWithText(string(R.string.period_form_name_duplicate)).assertExists()
        composeRule.onNodeWithText(string(R.string.period_form_end_before_start)).assertExists()
        composeRule.onNodeWithText(string(R.string.period_status_in_progress)).assertIsSelected()
        composeRule.onNodeWithText(string(R.string.period_status_closed)).performClick()
        composeRule.onNodeWithText(string(R.string.period_form_delete)).assertDoesNotExist()
        composeRule.onNodeWithText(string(R.string.program_form_save)).performScrollTo().performClick()
        assertEquals(listOf("status:${AcademicPeriodStatus.CLOSED}", "save"), events)
    }

    @Test
    fun formulario_eliminarPideConfirmacion() {
        val events = mutableListOf<String>()
        showForm(PeriodFormUiState(isEdit = true, load = PeriodFormLoad.READY, fields = PeriodFormFields("2026 – I")), events)

        composeRule.onNodeWithText(string(R.string.period_form_delete)).performScrollTo().performClick()
        composeRule.onNodeWithText(string(R.string.period_form_delete_message, "2026 – I")).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.editor_delete_confirm)).performClick()
        assertEquals(listOf("delete"), events)
    }

    @Test
    fun formulario_borradoBloqueado_seExplica() {
        showForm(
            PeriodFormUiState(
                isEdit = true,
                load = PeriodFormLoad.READY,
                fields = PeriodFormFields("2026 – I"),
                failure = PeriodFormFailure.DELETE_BLOCKED,
            ),
        )
        composeRule.onNodeWithText(string(R.string.period_form_delete_blocked)).assertIsDisplayed()
    }

    @Test
    fun formulario_atrasConCambiosSinGuardar_pideConfirmacion() {
        val events = mutableListOf<String>()
        showForm(
            PeriodFormUiState(isEdit = true, load = PeriodFormLoad.READY, fields = PeriodFormFields("2026 – I"), hasUnsavedChanges = true),
            events,
        )
        composeRule.onNodeWithContentDescription(string(R.string.action_back)).performClick()
        composeRule.onNodeWithText(string(R.string.program_form_discard_dialog_title)).assertIsDisplayed()
        assertEquals(emptyList<String>(), events)
    }
}
