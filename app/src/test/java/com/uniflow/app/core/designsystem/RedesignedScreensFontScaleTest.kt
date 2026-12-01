package com.uniflow.app.core.designsystem

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import com.uniflow.app.domain.academicengine.Eligibility
import com.uniflow.app.domain.model.AttemptStatus
import com.uniflow.app.domain.model.RequirementKind
import com.uniflow.app.domain.model.Task
import com.uniflow.app.domain.model.TaskPriority
import com.uniflow.app.domain.model.TaskStatus
import com.uniflow.app.domain.usecase.organization.OrganizationOverview
import com.uniflow.app.domain.usecase.organization.TaskItem
import com.uniflow.app.feature.eligibility.ELIGIBILITY_FILTERS
import com.uniflow.app.feature.eligibility.EligibilityContent
import com.uniflow.app.feature.eligibility.EligibilityRowUi
import com.uniflow.app.feature.eligibility.EligibilityUiState
import com.uniflow.app.feature.eligibility.MissingConditionUi
import com.uniflow.app.feature.organization.OrganizationActions
import com.uniflow.app.feature.organization.OrganizationContent
import com.uniflow.app.feature.organization.OrganizationUiState
import com.uniflow.app.feature.organization.OrganizationViewState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.LocalDate

/**
 * Pantallas rediseñadas en #133 con la fuente al máximo (2×) en el teléfono más estrecho
 * (320 dp): ningún texto visible se recorta (#57, DESIGN_SYSTEM §11).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RedesignedScreensFontScaleTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun showLarge(content: @Composable () -> Unit) {
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) {
                UniFlowTheme { Box(Modifier.width(320.dp)) { content() } }
            }
        }
    }

    /** Todos los textos medibles en pantalla, sin desborde visual. */
    private fun assertNoTextOverflows() {
        val nodes = composeRule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
            .fetchSemanticsNodes()
        assertTrue("No hay textos que medir", nodes.isNotEmpty())
        nodes.forEach { node ->
            val layouts = mutableListOf<TextLayoutResult>()
            node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
            layouts.forEach { layout ->
                assertFalse("Texto recortado: ${node.config.getOrNull(SemanticsProperties.Text)}", layout.hasVisualOverflow)
            }
        }
    }

    @Test
    fun queCursar_conFuenteMaxima() {
        showLarge {
            EligibilityContent(
                state = EligibilityUiState.Content(
                    filter = Eligibility.BLOCKED,
                    counts = ELIGIBILITY_FILTERS.associateWith { 12 },
                    rows = listOf(
                        EligibilityRowUi(
                            "c", "Formulación y Evaluación de Proyectos", "ABC-101", "Semestre IX", Eligibility.BLOCKED, null,
                            missing = listOf(MissingConditionUi(RequirementKind.PASSED, "Ingeniería de Sistemas", AttemptStatus.FAILED, false)),
                            alternativeCount = 1,
                        ),
                    ),
                ),
                onBack = {}, onFilterChange = {}, onOpenSubject = {}, onRetry = {},
            )
        }
        assertNoTextOverflows()
    }

    @Test
    fun tareas_conFuenteMaxima() {
        val today = LocalDate.of(2026, 11, 30)
        val task = Task(
            "t", "p", null, "Informe final de laboratorio de física", null, today.plusDays(2), 600,
            TaskPriority.HIGH, TaskStatus.PENDING, null, Instant.EPOCH, Instant.EPOCH,
        )
        val overview = OrganizationOverview("p", today, emptyList(), listOf(TaskItem(task, "Física II", false)), emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
        showLarge { OrganizationContent(OrganizationUiState.Content(overview), OrganizationViewState(), OrganizationActions()) }
        assertNoTextOverflows()
    }
}
