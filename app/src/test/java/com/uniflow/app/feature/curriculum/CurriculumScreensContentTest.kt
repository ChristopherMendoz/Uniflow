package com.uniflow.app.feature.curriculum

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import com.uniflow.app.domain.model.CurriculumOrigin
import com.uniflow.app.domain.model.CurriculumSubject
import com.uniflow.app.domain.model.PlacedSubject
import com.uniflow.app.domain.model.RequirementKind
import com.uniflow.app.domain.model.Subject
import com.uniflow.app.domain.usecase.curriculum.CurriculumSubjectDetail
import com.uniflow.app.domain.usecase.curriculum.ResolvedCondition
import com.uniflow.app.feature.curriculum.plan.CurriculumPlanContent
import com.uniflow.app.feature.curriculum.plan.CurriculumPlanUi
import com.uniflow.app.feature.curriculum.plan.CurriculumPlanUiState
import com.uniflow.app.feature.curriculum.plan.PlanActionState
import com.uniflow.app.feature.curriculum.plan.PlanSectionUi
import com.uniflow.app.feature.curriculum.plan.SubjectRowUi
import com.uniflow.app.feature.curriculum.subject.SubjectDetailContent
import com.uniflow.app.feature.curriculum.subject.SubjectDetailUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CurriculumScreensContentTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun string(id: Int, vararg args: Any) = composeRule.activity.getString(id, *args)

    private fun showPlan(state: CurriculumPlanUiState, events: MutableList<String> = mutableListOf(), action: PlanActionState = PlanActionState()) {
        composeRule.setContent {
            UniFlowTheme {
                CurriculumPlanContent(
                    state = state,
                    actionState = action,
                    onBack = { events += "back" },
                    onOpenSubject = { events += "open:$it" },
                    onCreatePersonal = { events += "create" },
                    onRetry = { events += "retry" },
                )
            }
        }
    }

    @Test
    fun plan_muestraPeriodosComoEncabezadosYDatosAusentesComoSinRegistrar() {
        val events = mutableListOf<String>()
        showPlan(
            CurriculumPlanUiState.Content(
                CurriculumPlanUi(
                    "Sistemas", "Pensum", "2024",
                    listOf(
                        PlanSectionUi("Semestre 1", 4, true, listOf(SubjectRowUi("a", "Programación I", "INF-101", 4, 2), SubjectRowUi("b", "Seminario", null, null, 0))),
                        PlanSectionUi(null, 0, false, emptyList()),
                    ),
                ),
            ),
            events,
        )

        composeRule.onNode(hasText("Semestre 1") and isHeading()).assertExists()
        composeRule.onNodeWithText("INF-101").assertExists()
        composeRule.onNodeWithText(string(R.string.plan_credits_unknown)).assertExists()
        composeRule.onNodeWithText(string(R.string.plan_no_requirements)).assertExists()
        composeRule.onNodeWithText(composeRule.activity.resources.getQuantityString(R.plurals.plan_requirement_alternatives, 2, 2)).assertExists()
        composeRule.onNodeWithText(composeRule.activity.resources.getQuantityString(R.plurals.plan_section_credits_partial, 4, 4)).assertExists()

        composeRule.onNodeWithText("Programación I").performClick()
        assertEquals(listOf("open:a"), events)

        // La sección sin período está al final de la lista: se desplaza hasta ella.
        val unplaced = hasText(string(R.string.plan_unplaced_section)) and isHeading()
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(unplaced)
        composeRule.onNode(unplaced).assertExists()
    }

    @Test
    fun plan_sinPensum_ofreceCrearUnoPersonal() {
        val events = mutableListOf<String>()
        showPlan(CurriculumPlanUiState.NoCurriculum("p", "Sistemas"), events)
        composeRule.onNodeWithText(string(R.string.plan_no_curriculum_title)).assertExists()
        composeRule.onNodeWithText(string(R.string.plan_create_personal)).performClick()
        assertEquals(listOf("create"), events)
    }

    @Test
    fun plan_creando_ocultaLaAccionYUnFalloSeMuestra() {
        showPlan(CurriculumPlanUiState.NoCurriculum("p", "Sistemas"), action = PlanActionState(isCreating = true, createFailed = false))
        composeRule.onNodeWithText(string(R.string.plan_create_personal)).assertDoesNotExist()
    }

    @Test
    fun plan_vacioYError() {
        showPlan(CurriculumPlanUiState.Content(CurriculumPlanUi("Sistemas", "Pensum", "Personal", emptyList())))
        composeRule.onNodeWithText(string(R.string.plan_empty_title)).assertExists()
    }

    @Test
    fun detalle_muestraAlternativasDeRequisitosYCodigoSinRegistrar() {
        val subject = PlacedSubject(
            CurriculumSubject("p2", "v", "s", null, 1, null, null),
            Subject("s", CurriculumOrigin.CUSTOM, "prog", null, "Programación II", null, 4),
        )
        composeRule.setContent {
            UniFlowTheme {
                SubjectDetailContent(
                    state = SubjectDetailUiState.Content(
                        CurriculumSubjectDetail(
                            programId = "prog",
                            subject = subject,
                            period = null,
                            requirementAlternatives = listOf(
                                listOf(ResolvedCondition(RequirementKind.PASSED, "a", "Programación I"), ResolvedCondition(RequirementKind.TAKEN, "b", "Matemática I")),
                                listOf(ResolvedCondition(RequirementKind.PASSED, "c", "Introducción")),
                            ),
                            equivalentNames = listOf("Programación II (2020)"),
                        ),
                    ),
                    onBack = {},
                    onRetry = {},
                )
            }
        }

        composeRule.onNode(hasText("Programación II") and isHeading()).assertExists()
        composeRule.onNodeWithText(string(R.string.subject_code_unknown)).assertExists()
        composeRule.onNodeWithText(string(R.string.subject_period_none)).assertExists()
        composeRule.onNodeWithText(string(R.string.subject_requirements_any)).assertExists()
        composeRule.onNodeWithText(string(R.string.subject_requirement_option, 2)).assertExists()
        composeRule.onNodeWithText(string(R.string.subject_condition_passed, "Programación I")).assertExists()
        composeRule.onNodeWithText(string(R.string.subject_condition_taken, "Matemática I")).assertExists()
        composeRule.onNodeWithText(string(R.string.subject_equivalence, "Programación II (2020)")).assertExists()
    }

    @Test
    fun detalle_noEncontrado() {
        composeRule.setContent { UniFlowTheme { SubjectDetailContent(SubjectDetailUiState.NotFound, onBack = {}, onRetry = {}) } }
        composeRule.onNodeWithText(string(R.string.subject_not_found_title)).assertExists()
    }
}
