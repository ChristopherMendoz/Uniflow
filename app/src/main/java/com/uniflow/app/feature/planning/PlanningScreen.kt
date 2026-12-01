package com.uniflow.app.feature.planning

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.uniflow.app.core.designsystem.component.IconCircle
import com.uniflow.app.core.designsystem.component.ProgressRing
import com.uniflow.app.core.designsystem.component.StatusPill
import com.uniflow.app.core.designsystem.theme.BrandColors
import com.uniflow.app.feature.eligibility.accent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.component.EmptyState
import com.uniflow.app.core.designsystem.component.ErrorState
import com.uniflow.app.core.designsystem.component.LoadingState
import com.uniflow.app.core.designsystem.component.PrimaryButton
import com.uniflow.app.core.designsystem.component.SecondaryButton
import com.uniflow.app.core.designsystem.component.StateAction
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import com.uniflow.app.domain.academicengine.Eligibility
import com.uniflow.app.domain.model.RequirementKind
import com.uniflow.app.domain.usecase.planning.PlanWarning
import com.uniflow.app.domain.usecase.planning.PlannedEntry
import com.uniflow.app.domain.usecase.planning.PlannedPeriod
import com.uniflow.app.domain.usecase.planning.PlanningState
import com.uniflow.app.feature.eligibility.EligibilityLabel
import com.uniflow.app.feature.periods.termOfYearLabel
import com.uniflow.app.feature.records.labelRes

/** Acciones de la pantalla, agrupadas para no repetir parámetros. */
data class PlanningActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onOpenPeriods: () -> Unit = {},
    val onAdd: (periodId: String) -> Unit = {},
    val onToggleCandidate: (subjectId: String) -> Unit = {},
    val onDismissSheet: () -> Unit = {},
    val onSave: () -> Unit = {},
    val onRemove: (plannedCourseId: String) -> Unit = {},
    val onDismissMessage: () -> Unit = {},
    val onOpenMaxLoad: () -> Unit = {},
    val onDismissMaxLoad: () -> Unit = {},
    val onSaveMaxLoad: (Int?) -> Unit = {},
)

@Composable
fun PlanningScreen(
    onBack: () -> Unit,
    onOpenPeriods: () -> Unit,
    viewModel: PlanningViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val actionsState by viewModel.actions.collectAsStateWithLifecycle()
    PlanningContent(
        state = state,
        actionsState = actionsState,
        actions = PlanningActions(
            onBack = onBack,
            onRetry = viewModel::retry,
            onOpenPeriods = onOpenPeriods,
            onAdd = viewModel::openAddSheet,
            onToggleCandidate = viewModel::toggleCandidate,
            onDismissSheet = viewModel::dismissSheet,
            onSave = viewModel::savePlan,
            onRemove = viewModel::remove,
            onDismissMessage = viewModel::dismissMessage,
            onOpenMaxLoad = viewModel::openMaxLoad,
            onDismissMaxLoad = viewModel::dismissMaxLoad,
            onSaveMaxLoad = viewModel::saveMaxLoad,
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanningContent(
    state: PlanningUiState,
    actionsState: PlanningActionsState,
    actions: PlanningActions,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(R.string.planning_title), style = MaterialTheme.typography.titleLarge)
                        Text(
                            stringResource(R.string.planning_subtitle),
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
    ) { innerPadding ->
        val contentModifier = Modifier.fillMaxSize().padding(innerPadding)
        when (state) {
            PlanningUiState.Loading -> LoadingState(modifier = contentModifier)
            PlanningUiState.Error -> ErrorState(
                title = stringResource(R.string.plan_error_title),
                message = stringResource(R.string.planning_error),
                onRetry = actions.onRetry,
                modifier = contentModifier,
            )
            PlanningUiState.NoActiveProgram -> EmptyState(
                title = stringResource(R.string.plan_no_program_title),
                message = stringResource(R.string.plan_no_program_message),
                action = StateAction(stringResource(R.string.action_back), actions.onBack),
                modifier = contentModifier,
            )
            PlanningUiState.NoCurriculum -> EmptyState(
                title = stringResource(R.string.plan_no_curriculum_title),
                message = stringResource(R.string.planning_no_plan),
                action = StateAction(stringResource(R.string.action_back), actions.onBack),
                modifier = contentModifier,
            )
            // Sin períodos futuros se muestra igualmente la estimación de graduación (#36).
            is PlanningUiState.Content -> PeriodList(state.planning, actionsState.isBusy, actions, contentModifier)
        }
    }

    actionsState.sheet?.let { sheet ->
        // Solo las que se ofrecen en la parte del año del período (#92).
        val period = (state as? PlanningUiState.Content)?.planning?.periods?.firstOrNull { it.period.id == sheet.periodId }
        AddSheet(sheet, period, actionsState.isBusy, actions)
    }
    if (actionsState.editingMaxLoad) {
        MaxLoadDialog((state as? PlanningUiState.Content)?.planning?.maxLoad, actions)
    }
    actionsState.message?.let { message ->
        AlertDialog(
            onDismissRequest = actions.onDismissMessage,
            text = {
                Text(
                    when (message) {
                        is PlanningMessage.Added -> buildString {
                            append(pluralStringResource(R.plurals.planning_added, message.added, message.added))
                            if (message.skipped > 0) append(" ").append(pluralStringResource(R.plurals.planning_skipped, message.skipped, message.skipped))
                        }
                        PlanningMessage.Failed -> stringResource(R.string.planning_failed)
                    },
                )
            },
            confirmButton = { TextButton(onClick = actions.onDismissMessage) { Text(stringResource(R.string.dialog_accept)) } },
        )
    }
}

@Composable
private fun PeriodList(planning: PlanningState.Ready, busy: Boolean, actions: PlanningActions, modifier: Modifier) {
    val spacing = UniFlowTheme.spacing
    val periods = planning.periods
    val itemModifier = Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth()
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(start = spacing.md, end = spacing.md, top = spacing.xs, bottom = spacing.xl),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item { MaxLoadCard(planning.maxLoad, busy, actions, itemModifier) }
        if (periods.isEmpty()) {
            item {
                Card(itemModifier, shape = MaterialTheme.shapes.large) {
                    Column(Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                        Text(stringResource(R.string.planning_no_periods_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                        Text(stringResource(R.string.planning_no_periods_message), style = MaterialTheme.typography.bodyMedium)
                        SecondaryButton(stringResource(R.string.home_open_periods), actions.onOpenPeriods, Modifier.fillMaxWidth(), enabled = !busy)
                    }
                }
            }
        }
        items(periods, key = { it.period.id }) { period -> PeriodCard(period, busy, actions, itemModifier) }
        item { GraduationEstimateCard(planning.estimate, busy, actions, itemModifier) }
        item {
            Row(itemModifier, horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                Icon(painterResource(R.drawable.ic_info), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.planning_intro), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Carga máxima por período del programa, con el acceso para cambiarla. */
@Composable
private fun MaxLoadCard(maxLoad: Int?, busy: Boolean, actions: PlanningActions, modifier: Modifier) {
    val spacing = UniFlowTheme.spacing
    Card(modifier, shape = MaterialTheme.shapes.large) {
        Row(
            Modifier.padding(start = spacing.md, top = spacing.sm, bottom = spacing.sm, end = spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            IconCircle(R.drawable.ic_trending_up, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer, size = 40.dp)
            Text(
                if (maxLoad == null) stringResource(R.string.planning_max_load_none) else pluralStringResource(R.plurals.planning_max_load, maxLoad, maxLoad),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = actions.onOpenMaxLoad, enabled = !busy) { Text(stringResource(R.string.planning_max_load_change)) }
        }
    }
}

/** Un período: su carga frente a la máxima, lo planificado y la acción para añadir. */
@Composable
private fun PeriodCard(period: PlannedPeriod, busy: Boolean, actions: PlanningActions, modifier: Modifier) {
    val spacing = UniFlowTheme.spacing
    val semantic = UniFlowTheme.semantic
    val count = period.entries.size
    val countText = if (period.maxLoad == null) {
        pluralStringResource(R.plurals.planning_count, count, count)
    } else {
        stringResource(R.string.planning_count_of_max, count, period.maxLoad)
    }
    Card(modifier, shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                IconCircle(R.drawable.ic_calendar_month, MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer, size = 40.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                    Text(period.period.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                    Text(countText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    when {
                        period.overloaded -> StatusPill(stringResource(R.string.planning_load_over), semantic.warningContainer, semantic.onWarningContainer)
                        period.maxLoad != null -> StatusPill(stringResource(R.string.planning_load_ok), semantic.successContainer, semantic.onSuccessContainer)
                    }
                }
                period.maxLoad?.let { max ->
                    val warning = period.overloaded
                    ProgressRing(
                        fraction = count.toFloat() / max,
                        description = countText,
                        size = 72.dp,
                        strokeWidth = 7.dp,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        progressColors = if (warning) listOf(semantic.warning, semantic.warning) else listOf(BrandColors.Green, BrandColors.GreenLight),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(stringResource(R.string.planning_load_ring, count, max), style = MaterialTheme.typography.titleSmall)
                            Text(stringResource(R.string.planning_load_ring_unit), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            if (period.overloaded) {
                Text("⚠ ${stringResource(R.string.planning_overloaded)}", style = MaterialTheme.typography.bodyMedium)
            }
            if (!period.acceptsNew) {
                Text(stringResource(R.string.planning_period_not_planned), style = MaterialTheme.typography.bodyMedium)
            }
            if (period.entries.isNotEmpty()) {
                Text(stringResource(R.string.planning_selected), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = spacing.xxs))
            }
            period.entries.forEach { entry -> EntryRow(entry, busy, actions) }
            if (period.acceptsNew) {
                SecondaryButton(
                    text = stringResource(R.string.planning_add),
                    onClick = { actions.onAdd(period.period.id) },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** Asignatura planificada: barra e icono del color de su elegibilidad, avisos y el botón para quitarla. */
@Composable
private fun EntryRow(entry: PlannedEntry, busy: Boolean, actions: PlanningActions) {
    val spacing = UniFlowTheme.spacing
    val name = entry.name ?: stringResource(R.string.planning_outside_plan)
    val accent = entry.eligibility?.accent() ?: MaterialTheme.colorScheme.outline
    val shape = MaterialTheme.shapes.medium
    Row(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(accent))
        Row(Modifier.weight(1f).padding(start = spacing.sm, top = spacing.xs, bottom = spacing.xs), verticalAlignment = Alignment.Top) {
            IconCircle(R.drawable.ic_menu_book, containerColor = accent.copy(alpha = 0.2f), contentColor = accent, size = 36.dp, modifier = Modifier.padding(top = spacing.xxs))
            Column(Modifier.weight(1f).padding(start = spacing.sm, top = spacing.xxs), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                Text(name, style = MaterialTheme.typography.titleSmall)
                entry.eligibility?.let { EligibilityLabel(it) }
                if (entry.notOffered) {
                    Text("⚠ ${stringResource(R.string.planning_not_offered)}", style = MaterialTheme.typography.bodySmall)
                }
                if (entry.alreadyRegistered) {
                    Text(stringResource(R.string.planning_already_registered), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                entry.warnings.forEach { warning ->
                    Text("⚠ ${warningText(warning)}", style = MaterialTheme.typography.bodySmall)
                }
            }
            IconButton(onClick = { actions.onRemove(entry.plannedCourseId) }, enabled = !busy) {
                Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.planning_remove, name))
            }
        }
    }
}

/** "Falta aprobar Programación I (reprobada); planificada antes, para 2026 – I". */
@Composable
private fun warningText(warning: PlanWarning): String {
    val action = stringResource(
        when (warning.kind) {
            RequirementKind.PASSED -> R.string.planning_warning_passed
            RequirementKind.TAKEN -> R.string.planning_warning_taken
            RequirementKind.CONCURRENT -> R.string.planning_warning_concurrent
        },
        warning.requiredName,
    )
    val status = when {
        warning.requiredInProgress -> stringResource(R.string.eligibility_required_in_progress)
        warning.requiredStatus == null -> stringResource(R.string.eligibility_required_never)
        else -> stringResource(warning.requiredStatus.labelRes).lowercase()
    }
    // Si estuviera planificada en un período anterior, se cumpliría: aquí solo puede estar en el mismo o después.
    val planned = warning.requiredPlannedIn?.let {
        stringResource(if (warning.kind == RequirementKind.CONCURRENT) R.string.planning_warning_planned_elsewhere else R.string.planning_warning_planned_not_earlier, it)
    }
    return listOfNotNull(stringResource(R.string.eligibility_need_with_status, action, status), planned).joinToString("; ")
}

/** Asignaturas que se pueden añadir: casillas con su estado de requisitos. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddSheet(sheet: AddSheetState, period: PlannedPeriod?, busy: Boolean, actions: PlanningActions) {
    val candidates = period?.offered.orEmpty()
    val spacing = UniFlowTheme.spacing
    ModalBottomSheet(onDismissRequest = actions.onDismissSheet) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.md)
                .padding(bottom = spacing.lg),
            verticalArrangement = Arrangement.spacedBy(spacing.xs),
        ) {
            Text(
                stringResource(R.string.planning_sheet_title, sheet.periodName),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                stringResource(R.string.planning_sheet_rule),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val term = period?.period?.termOfYear
            if (term != null) {
                Text(
                    stringResource(R.string.planning_offered_hint, termOfYearLabel(period.period.periodType, term)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val max = period?.maxLoad
            if (max != null && period.entries.size + sheet.selected.size > max) {
                Text("⚠ ${stringResource(R.string.planning_sheet_over_max, max)}", style = MaterialTheme.typography.bodySmall)
            }
            if (candidates.isEmpty()) {
                Text(stringResource(R.string.planning_no_candidates), style = MaterialTheme.typography.bodyMedium)
            }
            candidates.forEach { candidate ->
                val checked = candidate.subjectId in sheet.selected
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = spacing.minTouchTarget)
                        .toggleable(value = checked, enabled = !busy, role = Role.Checkbox, onValueChange = { actions.onToggleCandidate(candidate.subjectId) }),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                ) {
                    Checkbox(checked = checked, onCheckedChange = null, enabled = !busy)
                    Column(Modifier.weight(1f)) {
                        Text(candidate.name, style = MaterialTheme.typography.bodyLarge)
                        candidate.curricularPeriodName?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        EligibilityLabel(candidate.eligibility)
                        period?.offeredTogether?.get(candidate.subjectId)?.let { partners ->
                            Text(
                                stringResource(R.string.planning_together, partners.joinToString(", ") { it.name }),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
            PrimaryButton(
                text = pluralStringResource(R.plurals.planning_save, sheet.selected.size, sheet.selected.size),
                onClick = actions.onSave,
                enabled = sheet.selected.isNotEmpty() && !busy,
                modifier = Modifier.fillMaxWidth().padding(top = spacing.sm),
            )
        }
    }
}

/** Carga máxima de asignaturas por período (#35): número entero positivo o vacío para "sin límite". */
@Composable
private fun MaxLoadDialog(current: Int?, actions: PlanningActions) {
    var text by rememberSaveable { mutableStateOf(current?.toString().orEmpty()) }
    val value = text.trim().toIntOrNull()
    val invalid = text.isNotBlank() && (value == null || value < 1)
    AlertDialog(
        onDismissRequest = actions.onDismissMaxLoad,
        title = { Text(stringResource(R.string.planning_max_load_title)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.filter(Char::isDigit).take(2) },
                label = { Text(stringResource(R.string.planning_max_load_label)) },
                supportingText = { Text(stringResource(if (invalid) R.string.planning_max_load_invalid else R.string.planning_max_load_hint)) },
                isError = invalid,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        },
        confirmButton = {
            TextButton(onClick = { actions.onSaveMaxLoad(value) }, enabled = !invalid) { Text(stringResource(R.string.program_form_save)) }
        },
        dismissButton = { TextButton(onClick = actions.onDismissMaxLoad) { Text(stringResource(R.string.dialog_cancel)) } },
    )
}
