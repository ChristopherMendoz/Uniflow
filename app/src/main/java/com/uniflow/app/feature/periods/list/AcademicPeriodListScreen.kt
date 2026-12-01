package com.uniflow.app.feature.periods.list

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.uniflow.app.core.designsystem.component.IconCircle
import com.uniflow.app.core.designsystem.component.StatusPill
import com.uniflow.app.core.designsystem.theme.BrandColors
import com.uniflow.app.feature.periods.labelRes
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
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
                title = {
                    Column {
                        Text(stringResource(R.string.periods_title), style = MaterialTheme.typography.titleLarge)
                        Text(
                            stringResource(R.string.periods_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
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
                ExtendedFloatingActionButton(
                    onClick = { actions.onAddPeriod(state.programId) },
                    shape = CircleShape,
                    containerColor = BrandColors.ElectricBlue,
                    contentColor = Color.White,
                ) {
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
    val current = state.current
    val periods = state.periods
    LazyColumn(
        modifier = modifier,
        // Espacio inferior para que el botón flotante no tape la última tarjeta.
        contentPadding = PaddingValues(start = spacing.md, top = spacing.xs, end = spacing.md, bottom = spacing.huge + spacing.huge),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (current != null) {
            item(key = "actual") {
                CurrentPeriodCard(
                    period = current,
                    busy = busy,
                    onOpen = { actions.onOpenPeriod(state.programId, current.id) },
                    onQuickAction = { actions.onQuickAction(current) },
                    modifier = itemModifier.padding(bottom = spacing.lg),
                )
            }
        }
        item(key = "historial") {
            Text(
                text = stringResource(R.string.periods_history),
                style = MaterialTheme.typography.titleMedium,
                modifier = itemModifier.padding(bottom = spacing.sm).semantics { heading() },
            )
        }
        itemsIndexed(periods, key = { _, period -> period.id }) { index, period ->
            TimelineItem(
                period = period,
                isFirst = index == 0,
                isLast = index == periods.lastIndex,
                highlighted = period.id == current?.id,
                busy = busy,
                onOpen = { actions.onOpenPeriod(state.programId, period.id) },
                // El período actual ya ofrece su acción en la tarjeta destacada.
                onQuickAction = if (period.id == current?.id) null else ({ actions.onQuickAction(period) }),
                modifier = itemModifier,
            )
        }
    }
}

/** Color e icono de cada estado: cerrado en verde, en curso en el primario y planificado apagado. */
@Composable
private fun statusColor(status: AcademicPeriodStatus): Color = when (status) {
    AcademicPeriodStatus.CLOSED -> UniFlowTheme.semantic.success
    AcademicPeriodStatus.IN_PROGRESS -> MaterialTheme.colorScheme.primary
    AcademicPeriodStatus.PLANNED -> MaterialTheme.colorScheme.tertiary
}

@DrawableRes
private fun statusIcon(status: AcademicPeriodStatus): Int = when (status) {
    AcademicPeriodStatus.CLOSED -> R.drawable.ic_check
    AcademicPeriodStatus.IN_PROGRESS -> R.drawable.ic_schedule
    AcademicPeriodStatus.PLANNED -> R.drawable.ic_hourglass_empty
}

@Composable
private fun StatusLabel(status: AcademicPeriodStatus) {
    val color = statusColor(status)
    StatusPill(stringResource(status.labelRes), containerColor = color.copy(alpha = 0.2f), contentColor = MaterialTheme.colorScheme.onSurface)
}

@Composable
private fun DatesLine(period: AcademicPeriod) {
    periodDatesText(period)?.let { dates ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(UniFlowTheme.spacing.xxs)) {
            Icon(painterResource(R.drawable.ic_calendar_month), contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(dates, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun typeText(period: AcademicPeriod): String = listOfNotNull(
    stringResource(period.periodType.labelRes),
    period.termOfYear?.let { termOfYearLabel(period.periodType, it) },
).joinToString(" · ")

/** El período en curso, destacado, con su avance por días transcurridos. */
@Composable
private fun CurrentPeriodCard(period: AcademicPeriod, busy: Boolean, onOpen: () -> Unit, onQuickAction: () -> Unit, modifier: Modifier) {
    val spacing = UniFlowTheme.spacing
    Card(onClick = onOpen, modifier = modifier, shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                IconCircle(R.drawable.ic_calendar_month, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                    Text(stringResource(R.string.periods_current), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(period.name, style = MaterialTheme.typography.titleLarge)
                }
                StatusLabel(period.status)
            }
            Text(typeText(period), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            DatesLine(period)
            PeriodProgress.fraction(period, LocalDate.now())?.let { fraction ->
                val percent = (fraction * 100).roundToInt()
                val label = stringResource(R.string.periods_progress)
                val value = stringResource(R.string.periods_progress_value, percent)
                Column(
                    Modifier.padding(top = spacing.xs).clearAndSetSemantics { contentDescription = "$label: $value" },
                    verticalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    Row {
                        Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                        Text(value, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier.fillMaxWidth().height(8.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        strokeCap = StrokeCap.Round,
                        gapSize = 0.dp,
                        drawStopIndicator = {},
                    )
                }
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

/** Un período en la línea de tiempo: el icono de su estado unido a los demás por una línea. */
@Composable
private fun TimelineItem(
    period: AcademicPeriod,
    isFirst: Boolean,
    isLast: Boolean,
    highlighted: Boolean,
    busy: Boolean,
    onOpen: () -> Unit,
    onQuickAction: (() -> Unit)?,
    modifier: Modifier,
) {
    val spacing = UniFlowTheme.spacing
    val color = statusColor(period.status)
    val line = MaterialTheme.colorScheme.outlineVariant
    Row(modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
        Column(Modifier.width(32.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.width(2.dp).height(spacing.lg).background(if (isFirst) Color.Transparent else line))
            IconCircle(statusIcon(period.status), containerColor = color.copy(alpha = 0.22f), contentColor = color, size = 32.dp)
            Box(Modifier.width(2.dp).weight(1f).background(if (isLast) Color.Transparent else line))
        }
        Card(
            onClick = onOpen,
            modifier = Modifier.weight(1f).padding(bottom = spacing.sm),
            shape = MaterialTheme.shapes.large,
            border = if (highlighted) BorderStroke(1.5.dp, color) else null,
        ) {
            Column(Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    Text(period.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    StatusLabel(period.status)
                }
                Text(typeText(period), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                DatesLine(period)
                if (onQuickAction != null) {
                    SecondaryButton(
                        text = stringResource(period.status.quickActionRes),
                        onClick = onQuickAction,
                        enabled = !busy,
                        modifier = Modifier.padding(top = spacing.xs),
                    )
                }
            }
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
