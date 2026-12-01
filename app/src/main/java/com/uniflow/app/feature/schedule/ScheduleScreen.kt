package com.uniflow.app.feature.schedule

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.component.EmptyState
import com.uniflow.app.core.designsystem.component.ErrorState
import com.uniflow.app.core.designsystem.component.IconCircle
import com.uniflow.app.core.designsystem.component.LoadingState
import com.uniflow.app.core.designsystem.component.StateAction
import com.uniflow.app.core.designsystem.component.StatusPill
import com.uniflow.app.core.designsystem.component.actionGradient
import com.uniflow.app.core.designsystem.component.formatMinute
import com.uniflow.app.core.designsystem.theme.BrandColors
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import com.uniflow.app.domain.model.AcademicPeriodStatus
import com.uniflow.app.domain.model.ScheduleStatus
import com.uniflow.app.domain.usecase.schedule.ScheduleEntry
import com.uniflow.app.domain.usecase.schedule.ScheduleOverview
import com.uniflow.app.feature.periods.labelRes
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.TemporalAdjusters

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
                title = {
                    Column {
                        Text(stringResource(R.string.schedule_title), style = MaterialTheme.typography.headlineSmall)
                        Text(
                            stringResource(R.string.schedule_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = actions.onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.action_back))
                    }
                },
                actions = {
                    if (state is ScheduleUiState.Content) {
                        // Alterna entre el día elegido y la semana completa.
                        val week = viewState.view == ScheduleView.WEEK
                        IconButton(onClick = { actions.onSelectView(if (week) ScheduleView.DAY else ScheduleView.WEEK) }) {
                            Icon(
                                painterResource(if (week) R.drawable.ic_calendar_month else R.drawable.ic_view_timeline),
                                contentDescription = stringResource(if (week) R.string.schedule_show_day else R.string.schedule_show_week),
                            )
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            if (state is ScheduleUiState.Content) {
                val overview = state.overview
                FloatingActionButton(
                    onClick = {
                        val day = viewState.day.value.takeIf { viewState.view == ScheduleView.DAY }
                        actions.onOpenBlock(overview.programId, overview.period.id, null, day)
                    },
                    shape = CircleShape,
                    containerColor = BrandColors.ElectricBlue,
                    contentColor = Color.White,
                ) {
                    Icon(painterResource(R.drawable.ic_add), contentDescription = stringResource(R.string.schedule_add_block))
                }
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

/** La hora actual, renovada cada medio minuto para los estados «En curso» y «Próxima». */
@Composable
private fun rememberNow(): LocalDateTime {
    val now by produceState(LocalDateTime.now()) {
        while (true) {
            delay(30_000)
            value = LocalDateTime.now()
        }
    }
    return now
}

@Composable
private fun ScheduleBody(overview: ScheduleOverview, viewState: ScheduleViewState, actions: ScheduleActions, modifier: Modifier) {
    val spacing = UniFlowTheme.spacing
    val names = overview.entries.associate { it.block.id to it }
    val byDay = overview.entries.groupBy { it.block.dayOfWeek }
    val visible = visibleDays(overview.entries).let { days -> if (viewState.day in days) days else days + viewState.day }
    // «En curso» y «Próxima» solo tienen sentido en el período que se está cursando.
    val moment = if (overview.period.status == AcademicPeriodStatus.IN_PROGRESS) ScheduleTiming.moment(overview.entries, rememberNow()) else null
    val open = { entry: ScheduleEntry -> actions.onOpenBlock(overview.programId, overview.period.id, entry.block.id, null) }
    Box(modifier, contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.widthIn(max = spacing.maxContentWidth).fillMaxSize(),
            contentPadding = PaddingValues(start = spacing.md, end = spacing.md, top = spacing.xs, bottom = spacing.huge + spacing.huge),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            item { PeriodCard(overview, viewState, actions) }
            item { DayStrip(visible, viewState, actions) }
            if (overview.conflictCount > 0) {
                item {
                    Text(
                        "⚠ ${pluralStringResource(R.plurals.schedule_conflicts_summary, overview.conflictCount, overview.conflictCount)}",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
            val next = moment?.next
            if (next != null && moment.daysUntilNext != null) {
                item { NextClassCard(next, moment.daysUntilNext) { open(next) } }
            }
            if (overview.entries.isEmpty()) {
                item {
                    Text(stringResource(R.string.schedule_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                val days = if (viewState.view == ScheduleView.WEEK) visibleDays(overview.entries) else listOf(viewState.day)
                days.forEach { day ->
                    if (viewState.view == ScheduleView.WEEK) {
                        item(key = "dia-${day.value}") {
                            Text(dayName(day), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = spacing.xs).semantics { heading() })
                        }
                    }
                    val entries = byDay[day].orEmpty()
                    if (entries.isEmpty()) {
                        item(key = "vacio-${day.value}") {
                            Text(stringResource(R.string.schedule_day_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    items(entries, key = { it.block.id }) { entry ->
                        TimelineRow(
                            entry = entry,
                            all = names,
                            isNow = moment != null && entry.block.id in moment.current,
                            isNext = moment != null && moment.daysUntilNext == 0 && entry.block.id == moment.next?.block?.id,
                            onClick = { open(entry) },
                        )
                    }
                }
            }
        }
    }
}

/** Período del horario y su estado (provisional o confirmado). */
@Composable
private fun PeriodCard(overview: ScheduleOverview, viewState: ScheduleViewState, actions: ScheduleActions) {
    val spacing = UniFlowTheme.spacing
    Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            PeriodPicker(overview, actions)
            StatusPicker(overview.status, viewState, actions)
        }
    }
}

@Composable
private fun PeriodPicker(overview: ScheduleOverview, actions: ScheduleActions) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Icon(painterResource(R.drawable.ic_calendar_month), contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(UniFlowTheme.spacing.xs))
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

/**
 * Días de la semana actual en fichas de igual ancho (día y fecha). El elegido va con el degradado
 * de acción y el de hoy lleva un punto. Tocar uno muestra ese día.
 */
@Composable
private fun DayStrip(days: List<DayOfWeek>, viewState: ScheduleViewState, actions: ScheduleActions) {
    val spacing = UniFlowTheme.spacing
    val today = LocalDate.now()
    val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
        days.sortedBy { it.value }.forEach { day ->
            val date = monday.plusDays((day.value - 1).toLong())
            val isToday = date == today
            val name = dayName(day)
            DayChip(
                selected = viewState.view == ScheduleView.DAY && viewState.day == day,
                description = if (isToday) stringResource(R.string.schedule_today_marker, name) else name,
                onClick = {
                    actions.onSelectView(ScheduleView.DAY)
                    actions.onSelectDay(day)
                },
                modifier = Modifier.weight(1f),
            ) { color ->
                Text(dayShortName(day), style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1)
                Text(date.dayOfMonth.toString(), style = MaterialTheme.typography.titleLarge, color = color)
                Box(Modifier.size(5.dp).clip(CircleShape).background(if (isToday) color else Color.Transparent))
            }
        }
    }
}

@Composable
private fun DayChip(
    selected: Boolean,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.(Color) -> Unit,
) {
    val shape = MaterialTheme.shapes.medium
    // Sin seleccionar, con borde: en el tema claro el fondo es casi igual al de la pantalla (#57).
    val background = if (selected) {
        Modifier.actionGradient(shape)
    } else {
        Modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHigh).border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
    }
    val color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
    Column(
        modifier = modifier
            .heightIn(min = UniFlowTheme.spacing.minTouchTarget)
            .then(background)
            .selectable(selected = selected, onClick = onClick, role = Role.Tab)
            .clearAndSetSemantics {
                contentDescription = description
                this.selected = selected
            }
            .padding(vertical = UniFlowTheme.spacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        content(color)
    }
}

/** Color de acento estable de un bloque: la misma asignatura siempre del mismo color. */
@Composable
private fun accentOf(entry: ScheduleEntry): Color {
    val palette = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.tertiary,
        UniFlowTheme.semantic.success,
        UniFlowTheme.semantic.warning,
    )
    val key = entry.block.subjectId ?: entry.block.title ?: entry.block.id
    return palette[key.hashCode().mod(palette.size)]
}

/** Hora de inicio a la izquierda y el bloque a la derecha, como una línea de tiempo. */
@Composable
private fun TimelineRow(entry: ScheduleEntry, all: Map<String, ScheduleEntry>, isNow: Boolean, isNext: Boolean, onClick: () -> Unit) {
    val spacing = UniFlowTheme.spacing
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
        Text(
            formatMinute(entry.block.startMinute),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            // Con fuente grande se parte en dos líneas en vez de recortarse (#57).
            modifier = Modifier.width(64.dp).padding(top = spacing.sm).clearAndSetSemantics { },
        )
        BlockCard(entry, all, isNow, isNext, onClick, Modifier.weight(1f))
    }
}

@Composable
private fun BlockCard(entry: ScheduleEntry, all: Map<String, ScheduleEntry>, isNow: Boolean, isNext: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val spacing = UniFlowTheme.spacing
    val block = entry.block
    val conflict = entry.conflictsWith.isNotEmpty()
    val accent = accentOf(entry)
    val shape = MaterialTheme.shapes.large
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        border = if (conflict) BorderStroke(1.5.dp, MaterialTheme.colorScheme.error) else null,
    ) {
        Row(
            Modifier
                .height(IntrinsicSize.Min)
                .background(Brush.horizontalGradient(listOf(accent.copy(alpha = 0.26f), accent.copy(alpha = 0.06f)))),
        ) {
            Box(Modifier.width(5.dp).fillMaxHeight().background(accent))
            Row(
                Modifier.weight(1f).padding(spacing.sm),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            ) {
                IconCircle(
                    icon = if (entry.isSubject) R.drawable.ic_menu_book else R.drawable.ic_event,
                    containerColor = accent.copy(alpha = 0.22f),
                    contentColor = accent,
                    size = 40.dp,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                        Text(entryName(entry), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        when {
                            isNow -> StatusPill(stringResource(R.string.schedule_now), UniFlowTheme.semantic.successContainer, UniFlowTheme.semantic.onSuccessContainer)
                            isNext -> StatusPill(stringResource(R.string.schedule_next), MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
                        }
                    }
                    Text(timeRange(block.startMinute, block.endMinute), style = MaterialTheme.typography.bodyMedium)
                    block.location?.let { location ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                            Icon(painterResource(R.drawable.ic_place), contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(location, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    val details = listOfNotNull(
                        stringResource(R.string.schedule_activity).takeIf { !entry.isSubject },
                        entry.code,
                        block.instructor,
                        block.groupLabel?.let { stringResource(R.string.schedule_group, it) },
                    )
                    if (details.isNotEmpty()) {
                        Text(details.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (conflict) {
                        val others = entry.conflictsWith.mapNotNull(all::get)
                        Text(
                            "⚠ ${stringResource(R.string.schedule_conflict_with, others.map { entryName(it) }.joinToString(", "))}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
}

/** La próxima clase o actividad: cuándo es, a qué hora y dónde. */
@Composable
private fun NextClassCard(entry: ScheduleEntry, daysUntil: Int, onOpen: () -> Unit) {
    val spacing = UniFlowTheme.spacing
    val block = entry.block
    val day = when (daysUntil) {
        0 -> stringResource(R.string.schedule_today)
        1 -> stringResource(R.string.schedule_tomorrow)
        else -> dayName(block.dayOfWeek)
    }
    val details = listOfNotNull(stringResource(R.string.schedule_when, day, timeRange(block.startMinute, block.endMinute)), block.location)
    Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
        Row(
            Modifier.padding(spacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            IconCircle(R.drawable.ic_schedule, containerColor = MaterialTheme.colorScheme.tertiaryContainer, contentColor = MaterialTheme.colorScheme.onTertiaryContainer)
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.schedule_next_class), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(entryName(entry), style = MaterialTheme.typography.titleMedium)
                Text(details.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FilledTonalButton(onClick = onOpen) { Text(stringResource(R.string.schedule_open_detail)) }
        }
    }
}

val ScheduleStatus.labelRes: Int
    get() = when (this) {
        ScheduleStatus.PROVISIONAL -> R.string.schedule_status_provisional
        ScheduleStatus.CONFIRMED -> R.string.schedule_status_confirmed
    }
