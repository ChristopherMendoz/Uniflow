package com.uniflow.app.feature.schedule

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.component.EmptyState
import com.uniflow.app.core.designsystem.component.ErrorState
import com.uniflow.app.core.designsystem.component.LoadingState
import com.uniflow.app.core.designsystem.component.StateAction
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import com.uniflow.app.domain.model.ScheduleStatus
import com.uniflow.app.domain.usecase.schedule.ScheduleEntry
import com.uniflow.app.domain.usecase.schedule.ScheduleOverview
import com.uniflow.app.feature.periods.labelRes
import java.time.DayOfWeek

data class ScheduleActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onOpenPeriods: () -> Unit = {},
    val onSelectPeriod: (String) -> Unit = {},
    val onSelectView: (ScheduleView) -> Unit = {},
    val onSelectDay: (DayOfWeek) -> Unit = {},
    val onSetStatus: (ScheduleStatus) -> Unit = {},
    /** [blockId] `null` = bloque nuevo, con [day] propuesto. */
    val onOpenBlock: (programId: String, periodId: String, blockId: String?, day: Int?) -> Unit = { _, _, _, _ -> },
)

@Composable
fun ScheduleScreen(
    onBack: () -> Unit,
    onOpenPeriods: () -> Unit,
    onOpenBlock: (programId: String, periodId: String, blockId: String?, day: Int?) -> Unit,
    viewModel: ScheduleViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val viewState by viewModel.viewState.collectAsStateWithLifecycle()
    ScheduleContent(
        state = state,
        viewState = viewState,
        actions = ScheduleActions(
            onBack = onBack,
            onRetry = viewModel::retry,
            onOpenPeriods = onOpenPeriods,
            onSelectPeriod = viewModel::selectPeriod,
            onSelectView = viewModel::selectView,
            onSelectDay = viewModel::selectDay,
            onSetStatus = viewModel::setStatus,
            onOpenBlock = onOpenBlock,
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleContent(state: ScheduleUiState, viewState: ScheduleViewState, actions: ScheduleActions, modifier: Modifier = Modifier) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.schedule_title)) },
                navigationIcon = {
                    IconButton(onClick = actions.onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
        floatingActionButton = {
            if (state is ScheduleUiState.Content) {
                val overview = state.overview
                ExtendedFloatingActionButton(
                    onClick = {
                        val day = viewState.day.value.takeIf { viewState.view == ScheduleView.DAY }
                        actions.onOpenBlock(overview.programId, overview.period.id, null, day)
                    },
                    icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null) },
                    text = { Text(stringResource(R.string.schedule_add_block)) },
                )
            }
        },
    ) { innerPadding ->
        val contentModifier = Modifier.fillMaxSize().padding(innerPadding)
        when (state) {
            ScheduleUiState.Loading -> LoadingState(modifier = contentModifier)
            ScheduleUiState.Error -> ErrorState(
                title = stringResource(R.string.plan_error_title),
                message = stringResource(R.string.schedule_error),
                onRetry = actions.onRetry,
                modifier = contentModifier,
            )
            ScheduleUiState.NoActiveProgram -> EmptyState(
                title = stringResource(R.string.plan_no_program_title),
                message = stringResource(R.string.plan_no_program_message),
                action = StateAction(stringResource(R.string.action_back), actions.onBack),
                modifier = contentModifier,
            )
            ScheduleUiState.NoPeriods -> EmptyState(
                title = stringResource(R.string.schedule_no_periods_title),
                message = stringResource(R.string.schedule_no_periods_message),
                action = StateAction(stringResource(R.string.home_open_periods), actions.onOpenPeriods),
                modifier = contentModifier,
            )
            is ScheduleUiState.Content -> ScheduleBody(state.overview, viewState, actions, contentModifier)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScheduleBody(overview: ScheduleOverview, viewState: ScheduleViewState, actions: ScheduleActions, modifier: Modifier) {
    val spacing = UniFlowTheme.spacing
    val names = overview.entries.associate { it.block.id to it }
    val byDay = overview.entries.groupBy { it.block.dayOfWeek }
    val days = if (viewState.view == ScheduleView.WEEK) visibleDays(overview.entries) else listOf(viewState.day)
    val full: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }
    // Una columna en teléfonos; en tabletas, varios días lado a lado.
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 300.dp),
        modifier = modifier,
        contentPadding = PaddingValues(start = spacing.md, end = spacing.md, top = spacing.md, bottom = spacing.huge + spacing.huge),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
        horizontalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        item(span = full) { PeriodPicker(overview, actions) }
        item(span = full) { StatusPicker(overview.status, viewState, actions) }
        item(span = full) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                ScheduleView.entries.forEachIndexed { index, view ->
                    SegmentedButton(
                        selected = viewState.view == view,
                        onClick = { actions.onSelectView(view) },
                        shape = SegmentedButtonDefaults.itemShape(index, ScheduleView.entries.size),
                    ) {
                        Text(stringResource(if (view == ScheduleView.WEEK) R.string.schedule_view_week else R.string.schedule_view_day))
                    }
                }
            }
        }
        if (viewState.view == ScheduleView.DAY) {
            item(span = full) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    DayOfWeek.entries.forEach { day ->
                        val name = dayName(day)
                        FilterChip(
                            selected = viewState.day == day,
                            onClick = { actions.onSelectDay(day) },
                            label = { Text(dayShortName(day)) },
                            modifier = Modifier.semantics { contentDescription = name },
                        )
                    }
                }
            }
        }
        if (overview.conflictCount > 0) {
            item(span = full) {
                Text(
                    "⚠ ${pluralStringResource(R.plurals.schedule_conflicts_summary, overview.conflictCount, overview.conflictCount)}",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
        if (overview.entries.isEmpty()) {
            item(span = full) {
                Text(
                    stringResource(R.string.schedule_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (overview.entries.isNotEmpty() || viewState.view == ScheduleView.DAY) {
            items(days, key = { it.value }) { day ->
                DayCard(day, byDay[day].orEmpty(), names, overview, actions)
            }
        }
    }
}

@Composable
private fun PeriodPicker(overview: ScheduleOverview, actions: ScheduleActions) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text(
                stringResource(R.string.schedule_period, overview.period.name, stringResource(overview.period.status.labelRes)),
                modifier = Modifier.weight(1f, fill = false),
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            overview.periods.forEach { period ->
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.schedule_period_option, period.name, stringResource(period.status.labelRes))) },
                    onClick = { expanded = false; actions.onSelectPeriod(period.id) },
                    trailingIcon = if (period.id == overview.period.id) {
                        { Icon(painterResource(R.drawable.ic_check), contentDescription = stringResource(R.string.schedule_period_selected)) }
                    } else {
                        null
                    },
                )
            }
        }
    }
}

@Composable
private fun StatusPicker(status: ScheduleStatus, viewState: ScheduleViewState, actions: ScheduleActions) {
    val spacing = UniFlowTheme.spacing
    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        Text(stringResource(R.string.schedule_status_label), style = MaterialTheme.typography.labelLarge)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            ScheduleStatus.entries.forEachIndexed { index, option ->
                SegmentedButton(
                    selected = status == option,
                    onClick = { actions.onSetStatus(option) },
                    enabled = !viewState.isBusy,
                    shape = SegmentedButtonDefaults.itemShape(index, ScheduleStatus.entries.size),
                ) {
                    Text(stringResource(option.labelRes))
                }
            }
        }
        Text(
            stringResource(if (status == ScheduleStatus.CONFIRMED) R.string.schedule_status_confirmed_hint else R.string.schedule_status_provisional_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (viewState.statusFailed) {
            Text(
                stringResource(R.string.schedule_status_failed),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

@Composable
private fun DayCard(day: DayOfWeek, entries: List<ScheduleEntry>, all: Map<String, ScheduleEntry>, overview: ScheduleOverview, actions: ScheduleActions) {
    val spacing = UniFlowTheme.spacing
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            Text(dayName(day), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            if (entries.isEmpty()) {
                Text(stringResource(R.string.schedule_day_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            entries.forEach { entry ->
                BlockCard(entry, all) { actions.onOpenBlock(overview.programId, overview.period.id, entry.block.id, null) }
            }
        }
    }
}

@Composable
private fun BlockCard(entry: ScheduleEntry, all: Map<String, ScheduleEntry>, onClick: () -> Unit) {
    val spacing = UniFlowTheme.spacing
    val block = entry.block
    val conflict = entry.conflictsWith.isNotEmpty()
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = if (conflict) CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer) else CardDefaults.cardColors(),
    ) {
        Column(Modifier.padding(spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
            Text(timeRange(block.startMinute, block.endMinute), style = MaterialTheme.typography.labelLarge)
            Text(entryName(entry), style = MaterialTheme.typography.bodyLarge)
            val details = listOfNotNull(
                stringResource(R.string.schedule_activity).takeIf { !entry.isSubject },
                entry.code,
                block.location,
                block.instructor,
                block.groupLabel?.let { stringResource(R.string.schedule_group, it) },
            )
            if (details.isNotEmpty()) {
                Text(details.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
            }
            if (conflict) {
                val others = entry.conflictsWith.mapNotNull(all::get)
                Text(
                    "⚠ ${stringResource(R.string.schedule_conflict_with, others.map { entryName(it) }.joinToString(", "))}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }
    }
}

val ScheduleStatus.labelRes: Int
    get() = when (this) {
        ScheduleStatus.PROVISIONAL -> R.string.schedule_status_provisional
        ScheduleStatus.CONFIRMED -> R.string.schedule_status_confirmed
    }
