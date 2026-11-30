package com.uniflow.app.feature.eligibility

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.component.EmptyState
import com.uniflow.app.core.designsystem.component.ErrorState
import com.uniflow.app.core.designsystem.component.LoadingState
import com.uniflow.app.core.designsystem.component.StateAction
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import com.uniflow.app.domain.academicengine.Eligibility
import com.uniflow.app.domain.model.AttemptStatus
import com.uniflow.app.domain.model.RequirementKind
import com.uniflow.app.feature.periods.termOfYearLabel
import com.uniflow.app.feature.records.AttemptStatusLabel
import com.uniflow.app.feature.records.TransferredLabel
import com.uniflow.app.feature.records.labelRes

/* Presentación de la elegibilidad (DESIGN_SYSTEM §3.2): texto e icono, nunca solo color. */

@get:StringRes
val Eligibility.labelRes: Int
    get() = when (this) {
        Eligibility.AVAILABLE -> R.string.eligibility_available
        Eligibility.BLOCKED -> R.string.eligibility_blocked
        Eligibility.IN_PROGRESS -> R.string.attempt_status_in_progress
        Eligibility.APPROVED -> R.string.attempt_status_passed
    }

@get:StringRes
private val Eligibility.tabRes: Int
    get() = when (this) {
        Eligibility.AVAILABLE -> R.string.eligibility_tab_available
        Eligibility.BLOCKED -> R.string.eligibility_tab_blocked
        Eligibility.IN_PROGRESS -> R.string.eligibility_tab_in_progress
        Eligibility.APPROVED -> R.string.eligibility_tab_approved
    }

@get:DrawableRes
private val Eligibility.iconRes: Int
    get() = when (this) {
        Eligibility.AVAILABLE -> R.drawable.ic_lock_open
        Eligibility.BLOCKED -> R.drawable.ic_lock
        Eligibility.IN_PROGRESS -> R.drawable.ic_schedule
        Eligibility.APPROVED -> R.drawable.ic_check
    }

/** Color provisional hasta los roles semánticos de #4. Bloqueada es neutro: no es un error. */
@Composable
private fun Eligibility.color(): Color = when (this) {
    Eligibility.AVAILABLE, Eligibility.IN_PROGRESS -> MaterialTheme.colorScheme.primary
    Eligibility.APPROVED -> MaterialTheme.colorScheme.tertiary
    Eligibility.BLOCKED -> MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
fun EligibilityScreen(
    onBack: () -> Unit,
    onOpenSubject: (curriculumSubjectId: String) -> Unit,
    viewModel: EligibilityViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    EligibilityContent(
        state = state,
        onBack = onBack,
        onFilterChange = viewModel::onFilterChange,
        onOpenSubject = onOpenSubject,
        onRetry = viewModel::retry,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EligibilityContent(
    state: EligibilityUiState,
    onBack: () -> Unit,
    onFilterChange: (Eligibility) -> Unit,
    onOpenSubject: (String) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.eligibility_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { innerPadding ->
        val contentModifier = Modifier.fillMaxSize().padding(innerPadding)
        when (state) {
            EligibilityUiState.Loading -> LoadingState(modifier = contentModifier)
            EligibilityUiState.Error -> ErrorState(
                title = stringResource(R.string.plan_error_title),
                message = stringResource(R.string.eligibility_error),
                onRetry = onRetry,
                modifier = contentModifier,
            )
            EligibilityUiState.NoActiveProgram -> EmptyState(
                title = stringResource(R.string.plan_no_program_title),
                message = stringResource(R.string.plan_no_program_message),
                action = StateAction(stringResource(R.string.action_back), onBack),
                modifier = contentModifier,
            )
            EligibilityUiState.NoCurriculum -> EmptyState(
                title = stringResource(R.string.plan_no_curriculum_title),
                message = stringResource(R.string.eligibility_no_plan),
                action = StateAction(stringResource(R.string.action_back), onBack),
                modifier = contentModifier,
            )
            is EligibilityUiState.Content -> Column(contentModifier) {
                PrimaryScrollableTabRow(selectedTabIndex = ELIGIBILITY_FILTERS.indexOf(state.filter), edgePadding = UniFlowTheme.spacing.md) {
                    ELIGIBILITY_FILTERS.forEach { filter ->
                        Tab(
                            selected = state.filter == filter,
                            onClick = { onFilterChange(filter) },
                            text = { Text(stringResource(filter.tabRes, state.counts[filter] ?: 0)) },
                        )
                    }
                }
                if (state.rows.isEmpty()) {
                    EmptyState(
                        title = stringResource(
                            when (state.filter) {
                                Eligibility.AVAILABLE -> R.string.eligibility_empty_available
                                Eligibility.BLOCKED -> R.string.eligibility_empty_blocked
                                Eligibility.IN_PROGRESS -> R.string.eligibility_empty_in_progress
                                Eligibility.APPROVED -> R.string.eligibility_empty_approved
                            },
                        ),
                        message = stringResource(R.string.eligibility_empty_message),
                    )
                } else {
                    EligibilityList(state, onOpenSubject)
                }
            }
        }
    }
}

@Composable
private fun EligibilityList(state: EligibilityUiState.Content, onOpenSubject: (String) -> Unit) {
    val spacing = UniFlowTheme.spacing
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(spacing.md),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Text(
                stringResource(R.string.eligibility_criterion),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth(),
            )
        }
        items(state.rows, key = { it.curriculumSubjectId }) { row ->
            EligibilityCard(row, { onOpenSubject(row.curriculumSubjectId) }, Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth())
        }
    }
}

@Composable
private fun EligibilityCard(row: EligibilityRowUi, onClick: () -> Unit, modifier: Modifier) {
    val spacing = UniFlowTheme.spacing
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    Card(onClick = onClick, modifier = modifier) {
        Column(Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
            Text(row.name, style = MaterialTheme.typography.titleSmall)
            Text(
                listOfNotNull(row.code, row.periodName ?: stringResource(R.string.plan_unplaced_section)).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = secondary,
            )
            if (row.transferred) TransferredLabel() else EligibilityLabel(row.eligibility)
            if (row.offeredTerm != null && row.periodType != null &&
                (row.eligibility == Eligibility.AVAILABLE || row.eligibility == Eligibility.BLOCKED)
            ) {
                Text(
                    stringResource(R.string.eligibility_offered_in, termOfYearLabel(row.periodType, row.offeredTerm)),
                    style = MaterialTheme.typography.bodySmall,
                    color = secondary,
                )
            }

            // Repetirla: la reprobada o retirada queda disponible o bloqueada, pero se indica su último resultado.
            row.ownStatus?.takeIf { row.eligibility == Eligibility.AVAILABLE || row.eligibility == Eligibility.BLOCKED }?.let { last ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    Text(stringResource(R.string.eligibility_last_result), style = MaterialTheme.typography.bodySmall, color = secondary)
                    AttemptStatusLabel(last, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (row.viaEquivalence) {
                Text(
                    stringResource(if (row.eligibility == Eligibility.APPROVED) R.string.eligibility_approved_by_equivalence else R.string.eligibility_met_by_equivalence),
                    style = MaterialTheme.typography.bodySmall,
                    color = secondary,
                )
            }
            if (row.togetherWith.isNotEmpty()) {
                Text(stringResource(R.string.eligibility_together, row.togetherWith.joinToString(", ")), style = MaterialTheme.typography.bodySmall)
            }
            if (row.missing.isNotEmpty()) {
                Text(
                    stringResource(if (row.alternativeCount > 1) R.string.eligibility_missing_closest else R.string.eligibility_missing),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(top = spacing.xxs),
                )
                row.missing.forEach { Text("• ${missingText(it)}", style = MaterialTheme.typography.bodyMedium) }
            }
        }
    }
}

/** "Aprobar Programación I (reprobada)", "Haber cursado Matemática (en curso: aún no cuenta)". */
@Composable
private fun missingText(condition: MissingConditionUi): String {
    val action = stringResource(
        when (condition.kind) {
            RequirementKind.PASSED -> R.string.eligibility_need_passed
            RequirementKind.TAKEN -> R.string.eligibility_need_taken
            RequirementKind.CONCURRENT -> R.string.eligibility_need_concurrent
        },
        condition.requiredName,
    )
    val status = when {
        condition.requiredInProgress -> stringResource(R.string.eligibility_required_in_progress)
        condition.requiredStatus == null -> stringResource(R.string.eligibility_required_never)
        else -> stringResource(condition.requiredStatus.labelRes).lowercase()
    }
    return stringResource(R.string.eligibility_need_with_status, action, status)
}

/** Icono y texto de la elegibilidad; TalkBack lo lee como un solo texto. */
@Composable
fun EligibilityLabel(eligibility: Eligibility) {
    val label = stringResource(eligibility.labelRes)
    val color = eligibility.color()
    Row(
        modifier = Modifier.clearAndSetSemantics { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(UniFlowTheme.spacing.xxs),
    ) {
        Icon(painterResource(eligibility.iconRes), contentDescription = null, tint = color, modifier = Modifier.size(UniFlowTheme.spacing.lg))
        Text(label, style = MaterialTheme.typography.labelLarge, color = color)
    }
}

@Preview(name = "Qué puedo cursar · claro", showBackground = true)
@Composable
private fun EligibilityLightPreview() {
    UniFlowTheme(darkTheme = false) {
        EligibilityContent(
            state = EligibilityUiState.Content(
                filter = Eligibility.BLOCKED,
                counts = mapOf(Eligibility.AVAILABLE to 4, Eligibility.BLOCKED to 1, Eligibility.IN_PROGRESS to 2, Eligibility.APPROVED to 9),
                rows = listOf(
                    EligibilityRowUi(
                        "c", "Programación II", "INF-102", "Semestre 2", Eligibility.BLOCKED, null,
                        missing = listOf(
                            MissingConditionUi(RequirementKind.PASSED, "Programación I", AttemptStatus.FAILED, false),
                            MissingConditionUi(RequirementKind.TAKEN, "Matemática I", AttemptStatus.IN_PROGRESS, true),
                        ),
                        alternativeCount = 1,
                    ),
                ),
            ),
            onBack = {}, onFilterChange = {}, onOpenSubject = {}, onRetry = {},
        )
    }
}
