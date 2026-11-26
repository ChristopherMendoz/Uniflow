package com.uniflow.app.feature.periods.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.component.EmptyState
import com.uniflow.app.core.designsystem.component.ErrorState
import com.uniflow.app.core.designsystem.component.LoadingState
import com.uniflow.app.core.designsystem.component.SecondaryButton
import com.uniflow.app.core.designsystem.component.StateAction
import com.uniflow.app.core.designsystem.component.formatDate
import com.uniflow.app.core.designsystem.component.rememberDateFormatter
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import com.uniflow.app.domain.model.AcademicPeriod
import com.uniflow.app.domain.model.AcademicPeriodStatus
import com.uniflow.app.domain.model.PeriodType
import com.uniflow.app.feature.curriculum.editor.labelRes
import com.uniflow.app.feature.periods.quickActionRes
import com.uniflow.app.feature.periods.sectionRes
import com.uniflow.app.feature.periods.termOfYearLabel
import java.time.Instant
import java.time.LocalDate

/** Acciones de la lista, agrupadas para no repetir parámetros. */
data class PeriodListActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onAddPeriod: (programId: String) -> Unit = {},
    val onOpenPeriod: (programId: String, periodId: String) -> Unit = { _, _ -> },
    val onQuickAction: (AcademicPeriod) -> Unit = {},
    val onDismissFailure: () -> Unit = {},
)

@Composable
fun AcademicPeriodListScreen(
    onBack: () -> Unit,
    onAddPeriod: (programId: String) -> Unit,
    onOpenPeriod: (programId: String, periodId: String) -> Unit,
    viewModel: AcademicPeriodListViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val actionsState by viewModel.actions.collectAsStateWithLifecycle()
    AcademicPeriodListContent(
        state = state,
        actionsState = actionsState,
        actions = PeriodListActions(
            onBack = onBack,
            onRetry = viewModel::retry,
            onAddPeriod = onAddPeriod,
            onOpenPeriod = onOpenPeriod,
            onQuickAction = viewModel::applyQuickAction,
            onDismissFailure = viewModel::dismissFailure,
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AcademicPeriodListContent(
    state: PeriodListUiState,
    actionsState: PeriodListActionsState,
    actions: PeriodListActions,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.periods_title)) },
                navigationIcon = {
                    IconButton(onClick = actions.onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
        floatingActionButton = {
            // Con la lista vacía, la acción la ofrece el estado vacío (una sola acción primaria).
            if (state is PeriodListUiState.Content && state.sections.isNotEmpty()) {
                // Variante con contenido explícito: la de `text`/`icon` no expone la etiqueta a TalkBack.
                ExtendedFloatingActionButton(onClick = { actions.onAddPeriod(state.programId) }) {
                    Icon(painterResource(R.drawable.ic_add), contentDescription = null)
                    Spacer(Modifier.width(UniFlowTheme.spacing.sm))
                    Text(stringResource(R.string.periods_add))
                }
            }
        },
    ) { innerPadding ->
        val contentModifier = Modifier.fillMaxSize().padding(innerPadding)
        when (state) {
            PeriodListUiState.Loading -> LoadingState(modifier = contentModifier)
            PeriodListUiState.Error -> ErrorState(
                title = stringResource(R.string.periods_error_title),
                message = stringResource(R.string.periods_error_message),
                onRetry = actions.onRetry,
                modifier = contentModifier,
            )
            PeriodListUiState.NoActiveProgram -> EmptyState(
                title = stringResource(R.string.periods_no_program_title),
                message = stringResource(R.string.periods_no_program_message),
                action = StateAction(stringResource(R.string.action_back), actions.onBack),
                modifier = contentModifier,
            )
            is PeriodListUiState.Content -> if (state.sections.isEmpty()) {
                EmptyState(
                    title = stringResource(R.string.periods_empty_title),
                    message = stringResource(R.string.periods_empty_message),
                    action = StateAction(stringResource(R.string.periods_add)) { actions.onAddPeriod(state.programId) },
                    modifier = contentModifier,
                )
            } else {
                PeriodList(state, actionsState.isBusy, actions, contentModifier)
            }
        }
    }

    if (actionsState.failed) {
        AlertDialog(
            onDismissRequest = actions.onDismissFailure,
            title = { Text(stringResource(R.string.periods_error_title)) },
            text = { Text(stringResource(R.string.periods_action_failed)) },
            confirmButton = { TextButton(onClick = actions.onDismissFailure) { Text(stringResource(R.string.dialog_accept)) } },
        )
    }
}

@Composable
private fun PeriodList(state: PeriodListUiState.Content, busy: Boolean, actions: PeriodListActions, modifier: Modifier) {
    val spacing = UniFlowTheme.spacing
    val itemModifier = Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth()
    LazyColumn(
        modifier = modifier,
        // Espacio inferior para que el botón flotante no tape la última tarjeta.
        contentPadding = PaddingValues(start = spacing.md, top = spacing.md, end = spacing.md, bottom = spacing.huge + spacing.huge),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        state.sections.forEach { section ->
            item(key = section.status.name) {
                Text(
                    text = stringResource(section.status.sectionRes),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = itemModifier.padding(top = spacing.sm).semantics { heading() },
                )
            }
            items(section.periods, key = { it.id }) { period ->
                PeriodCard(
                    period = period,
                    busy = busy,
                    onOpen = { actions.onOpenPeriod(state.programId, period.id) },
                    onQuickAction = { actions.onQuickAction(period) },
                    modifier = itemModifier,
                )
            }
        }
    }
}

@Composable
private fun PeriodCard(
    period: AcademicPeriod,
    busy: Boolean,
    onOpen: () -> Unit,
    onQuickAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = UniFlowTheme.spacing
    Card(onClick = onOpen, modifier = modifier) {
        Column(Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
            Text(period.name, style = MaterialTheme.typography.titleMedium)
            Text(
                text = listOfNotNull(
                    stringResource(period.periodType.labelRes),
                    period.termOfYear?.let { termOfYearLabel(period.periodType, it) },
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            periodDatesText(period)?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            SecondaryButton(
                text = stringResource(period.status.quickActionRes),
                onClick = onQuickAction,
                enabled = !busy,
                modifier = Modifier.padding(top = spacing.xs),
            )
        }
    }
}

/** "1 mar 2026 – 30 jun 2026", "Desde …", "Hasta …" o `null` si no hay fechas. */
@Composable
private fun periodDatesText(period: AcademicPeriod): String? {
    val formatter = rememberDateFormatter()
    val start = period.startDate?.let { formatter.formatDate(it) }
    val end = period.endDate?.let { formatter.formatDate(it) }
    return when {
        start != null && end != null -> stringResource(R.string.periods_dates_range, start, end)
        start != null -> stringResource(R.string.periods_dates_from, start)
        end != null -> stringResource(R.string.periods_dates_until, end)
        else -> null
    }
}

private val previewPeriods = listOf(
    AcademicPeriod(
        "1", "p", "2026 – I semestre", PeriodType.SEMESTER, LocalDate.of(2026, 2, 2), LocalDate.of(2026, 6, 30),
        AcademicPeriodStatus.IN_PROGRESS, Instant.EPOCH, Instant.EPOCH,
    ),
    AcademicPeriod("2", "p", "2026 – II semestre", PeriodType.SEMESTER, null, null, AcademicPeriodStatus.PLANNED, Instant.EPOCH, Instant.EPOCH),
)

@Preview(name = "Períodos · claro", showBackground = true)
@Composable
private fun PeriodListLightPreview() {
    UniFlowTheme(darkTheme = false) {
        AcademicPeriodListContent(
            state = PeriodListUiState.Content("p", previewPeriods.toSections()),
            actionsState = PeriodListActionsState(),
            actions = PeriodListActions(),
        )
    }
}

@Preview(name = "Períodos · oscuro · vacío", showBackground = true)
@Composable
private fun PeriodListDarkEmptyPreview() {
    UniFlowTheme(darkTheme = true) {
        AcademicPeriodListContent(
            state = PeriodListUiState.Content("p", emptyList()),
            actionsState = PeriodListActionsState(),
            actions = PeriodListActions(),
        )
    }
}
