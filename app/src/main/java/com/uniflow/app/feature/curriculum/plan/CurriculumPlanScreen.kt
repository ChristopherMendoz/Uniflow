package com.uniflow.app.feature.curriculum.plan

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.ui.semantics.Role
import com.uniflow.app.domain.model.AttemptStatus
import androidx.compose.foundation.layout.Arrangement
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import com.uniflow.app.core.designsystem.component.ProgressRing
import com.uniflow.app.core.designsystem.component.StatusPill
import com.uniflow.app.core.designsystem.component.actionGradient
import com.uniflow.app.core.designsystem.theme.BrandColors
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.component.EmptyState
import com.uniflow.app.core.designsystem.component.ErrorState
import com.uniflow.app.core.designsystem.component.LoadingState
import com.uniflow.app.core.designsystem.component.PrimaryButton
import com.uniflow.app.core.designsystem.component.StateAction
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import com.uniflow.app.feature.records.AttemptStatusLabel
import com.uniflow.app.feature.records.TransferredLabel

@Composable
fun CurriculumPlanScreen(
    onBack: () -> Unit,
    onOpenSubject: (String) -> Unit,
    onEdit: () -> Unit,
    onImport: () -> Unit = {},
    onOpenCatalog: (programId: String) -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: CurriculumPlanViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val actionState by viewModel.actionState.collectAsStateWithLifecycle()
    val selection by viewModel.selection.collectAsStateWithLifecycle()
    val fallbackName = stringResource(R.string.plan_title)
    val versionLabel = stringResource(R.string.plan_personal_version_label)
    CurriculumPlanContent(
        modifier = modifier,
        state = state,
        actionState = actionState,
        onBack = onBack,
        onOpenSubject = onOpenSubject,
        onCreatePersonal = { viewModel.createPersonalCurriculum(fallbackName, versionLabel) },
        onRetry = viewModel::retry,
        onEdit = onEdit,
        onImport = onImport,
        onOpenCatalog = onOpenCatalog,
        selection = selection,
        selectionActions = PlanSelectionActions(
            onStart = viewModel::startSelection,
            onCancel = viewModel::cancelSelection,
            onToggleSubject = viewModel::toggleSubject,
            onToggleSection = viewModel::toggleSection,
            onOpenResultForm = viewModel::openResultForm,
            onStatusChange = viewModel::onBulkStatusChange,
            onPeriodChange = viewModel::onBulkPeriodChange,
            onDismissResultForm = viewModel::dismissResultForm,
            onApply = viewModel::applyBulkResult,
            onDismissSummary = viewModel::dismissSummary,
            onDismissFailure = viewModel::dismissFailure,
        ),
    )
}

/** Acciones del modo de selección múltiple. */
data class PlanSelectionActions(
    val onStart: () -> Unit = {},
    val onCancel: () -> Unit = {},
    val onToggleSubject: (String) -> Unit = {},
    val onToggleSection: (Int) -> Unit = {},
    val onOpenResultForm: () -> Unit = {},
    val onStatusChange: (AttemptStatus) -> Unit = {},
    val onPeriodChange: (String?) -> Unit = {},
    val onDismissResultForm: () -> Unit = {},
    val onApply: () -> Unit = {},
    val onDismissSummary: () -> Unit = {},
    val onDismissFailure: () -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CurriculumPlanContent(
    state: CurriculumPlanUiState,
    actionState: PlanActionState,
    onBack: () -> Unit,
    onOpenSubject: (String) -> Unit,
    onCreatePersonal: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    onEdit: () -> Unit = {},
    /** Importar el pensum desde un documento (#45). */
    onImport: () -> Unit = {},
    /** Elegir el pensum del catálogo (#22). */
    onOpenCatalog: (programId: String) -> Unit = {},
    selection: PlanSelectionState = PlanSelectionState(),
    selectionActions: PlanSelectionActions = PlanSelectionActions(),
) {
    val content = state as? CurriculumPlanUiState.Content
    val selecting = selection.isActive && content != null
    // Atrás sale del modo de selección antes que de la pantalla.
    BackHandler(enabled = selecting, onBack = selectionActions.onCancel)
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            if (selecting) {
                TopAppBar(
                    title = { Text(pluralStringResource(R.plurals.plan_selected_count, selection.selected.size, selection.selected.size)) },
                    navigationIcon = {
                        IconButton(onClick = selectionActions.onCancel) {
                            Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.plan_select_cancel))
                        }
                    },
                )
            } else {
                TopAppBar(
                    title = { Text(stringResource(R.string.plan_title)) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.action_back))
                        }
                    },
                    actions = {
                        if (content != null && !content.plan.isEmpty) {
                            TextButton(onClick = selectionActions.onStart) { Text(stringResource(R.string.plan_select)) }
                        }
                        // Solo los pensums personales se editan.
                        if (content?.plan?.isEditable == true) {
                            IconButton(onClick = onEdit) {
                                Icon(painterResource(R.drawable.ic_edit), contentDescription = stringResource(R.string.plan_edit))
                            }
                        }
                    },
                )
            }
        },
        bottomBar = {
            if (selecting) {
                Surface(tonalElevation = UniFlowTheme.spacing.xxs) {
                    PrimaryButton(
                        text = stringResource(R.string.plan_select_register),
                        onClick = selectionActions.onOpenResultForm,
                        enabled = selection.selected.isNotEmpty() && !selection.isSaving,
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(UniFlowTheme.spacing.md),
                    )
                }
            }
        },
    ) { innerPadding ->
        val contentModifier = Modifier.fillMaxSize().padding(innerPadding)
        when (state) {
            CurriculumPlanUiState.Loading -> LoadingState(modifier = contentModifier, message = stringResource(R.string.plan_loading))
            CurriculumPlanUiState.Error -> ErrorState(
                title = stringResource(R.string.plan_error_title),
                message = stringResource(R.string.plan_error_message),
                onRetry = onRetry,
                modifier = contentModifier,
            )
            CurriculumPlanUiState.NoActiveProgram -> EmptyState(
                title = stringResource(R.string.plan_no_program_title),
                message = stringResource(R.string.plan_no_program_message),
                action = StateAction(stringResource(R.string.action_back), onBack),
                modifier = contentModifier,
            )
            is CurriculumPlanUiState.NoCurriculum ->
                NoCurriculum(state, actionState, onCreatePersonal, onImport, { onOpenCatalog(state.programId) }, contentModifier)
            is CurriculumPlanUiState.Content -> if (state.plan.isEmpty) {
                Column(contentModifier) {
                    PlanHeader(state.plan, Modifier.padding(UniFlowTheme.spacing.md))
                    EmptyState(
                        title = stringResource(R.string.plan_empty_title),
                        message = stringResource(R.string.plan_empty_message),
                        action = StateAction(stringResource(R.string.plan_edit), onEdit).takeIf { state.plan.isEditable },
                    )
                }
            } else {
                PlanList(state.plan, onOpenSubject, contentModifier, selection.takeIf { selecting }, selectionActions)
            }
        }
    }
    SelectionDialogs(selection, selectionActions)
}

@Composable
private fun SelectionDialogs(selection: PlanSelectionState, actions: PlanSelectionActions) {
    selection.form?.let { BulkResultSheet(it, selection.isSaving, selection.selected.size, actions) }
    selection.summary?.let { summary ->
        AlertDialog(
            onDismissRequest = actions.onDismissSummary,
            title = { Text(pluralStringResource(R.plurals.plan_bulk_registered, summary.registered, summary.registered)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(UniFlowTheme.spacing.xs)) {
                    if (summary.skippedInProgress.isNotEmpty()) {
                        Text(stringResource(R.string.plan_bulk_skipped_in_progress, summary.skippedInProgress.joinToString(", ")))
                    }
                    if (summary.skippedPeriodUsed.isNotEmpty()) {
                        Text(stringResource(R.string.plan_bulk_skipped_period, summary.skippedPeriodUsed.joinToString(", ")))
                    }
                    if (summary.notOffered.isNotEmpty()) {
                        Text(stringResource(R.string.plan_bulk_not_offered, summary.notOffered.joinToString(", ")))
                    }
                    if (summary.skippedOther.isNotEmpty()) {
                        Text(stringResource(R.string.plan_bulk_skipped_other, summary.skippedOther.joinToString(", ")))
                    }
                }
            },
            confirmButton = { TextButton(onClick = actions.onDismissSummary) { Text(stringResource(R.string.dialog_accept)) } },
        )
    }
    if (selection.failed) {
        AlertDialog(
            onDismissRequest = actions.onDismissFailure,
            title = { Text(stringResource(R.string.plan_error_title)) },
            text = { Text(stringResource(R.string.plan_bulk_failed)) },
            confirmButton = { TextButton(onClick = actions.onDismissFailure) { Text(stringResource(R.string.dialog_accept)) } },
        )
    }
}

/** Resultado y período comunes para las asignaturas seleccionadas. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BulkResultSheet(form: BulkResultForm, saving: Boolean, count: Int, actions: PlanSelectionActions) {
    val spacing = UniFlowTheme.spacing
    ModalBottomSheet(onDismissRequest = actions.onDismissResultForm) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.md)
                .padding(bottom = spacing.lg),
            verticalArrangement = Arrangement.spacedBy(spacing.xs),
        ) {
            Text(
                pluralStringResource(R.plurals.plan_bulk_title, count, count),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            Text(stringResource(R.string.attempt_form_result), style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
            Column(Modifier.selectableGroup()) {
                AttemptStatus.entries.forEach { status ->
                    SheetOption(form.status == status, !saving, { actions.onStatusChange(status) }) {
                        AttemptStatusLabel(status, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            Text(stringResource(R.string.attempt_form_period), style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
            Text(
                stringResource(R.string.plan_bulk_period_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Column(Modifier.selectableGroup()) {
                SheetOption(form.periodId == null, !saving, { actions.onPeriodChange(null) }) {
                    Text(stringResource(R.string.attempt_form_no_period), style = MaterialTheme.typography.bodyLarge)
                }
                form.periodOptions.forEach { period ->
                    SheetOption(form.periodId == period.id, !saving, { actions.onPeriodChange(period.id) }) {
                        Text(period.name, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            PrimaryButton(
                text = stringResource(if (saving) R.string.program_form_saving else R.string.program_form_save),
                onClick = actions.onApply,
                enabled = !saving,
                modifier = Modifier.fillMaxWidth().padding(top = spacing.sm),
            )
        }
    }
}

/** Opción excluyente: la fila completa es el objetivo táctil. */
@Composable
private fun SheetOption(selected: Boolean, enabled: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    val spacing = UniFlowTheme.spacing
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = spacing.minTouchTarget)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        content()
    }
}

@Composable
private fun NoCurriculum(
    state: CurriculumPlanUiState.NoCurriculum,
    actionState: PlanActionState,
    onCreatePersonal: () -> Unit,
    onImport: () -> Unit,
    onOpenCatalog: () -> Unit,
    modifier: Modifier,
) {
    Column(modifier) {
        if (actionState.createFailed) {
            Text(
                text = stringResource(R.string.plan_create_personal_failed),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .padding(UniFlowTheme.spacing.md)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        val create = StateAction(stringResource(R.string.plan_create_personal), onCreatePersonal)
        val import = StateAction(stringResource(R.string.plan_import_document), onImport)
        // Con catálogo, elegir de él va primero; crear e importar quedan como alternativas (#22).
        val actions = if (state.catalogAvailable) {
            listOf(StateAction(stringResource(R.string.plan_choose_catalog), onOpenCatalog), create, import)
        } else {
            listOf(create, import)
        }
        EmptyState(
            title = stringResource(R.string.plan_no_curriculum_title),
            message = stringResource(if (state.catalogAvailable) R.string.plan_no_curriculum_message_catalog else R.string.plan_no_curriculum_message),
            action = actions.first().takeIf { !actionState.isCreating },
            // Dentro del estado vacío: fuera de él quedaba debajo de la pantalla, porque ocupa toda la altura.
            secondaryAction = actions[1].takeIf { !actionState.isCreating },
            tertiaryAction = actions.getOrNull(2)?.takeIf { !actionState.isCreating },
        )
    }
}

@Composable
private fun PlanHeader(plan: CurriculumPlanUi, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(UniFlowTheme.spacing.xxs)) {
        plan.programName?.let {
            Text(it, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
        }
        Text(
            text = "${plan.curriculumName} · ${stringResource(R.string.plan_version, plan.versionLabel)}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** [selection] no nulo = modo de selección: las tarjetas se marcan en lugar de abrirse. */
@Composable
private fun PlanList(
    plan: CurriculumPlanUi,
    onOpenSubject: (String) -> Unit,
    modifier: Modifier,
    selection: PlanSelectionState? = null,
    selectionActions: PlanSelectionActions = PlanSelectionActions(),
) {
    val spacing = UniFlowTheme.spacing
    // Plegados o abiertos a mano; por defecto, los completados se pliegan (#4).
    var toggled by rememberSaveable { mutableStateOf(setOf<Int>()) }
    val lastIndex = plan.sections.lastIndex
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(spacing.md),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val width = Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth()
        item { PlanOverview(plan, width) }
        item {
            Text(
                stringResource(R.string.plan_timeline_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = width.padding(top = spacing.sm).semantics { heading() },
            )
        }
        plan.sections.forEachIndexed { index, section ->
            val defaultExpanded = section.progress != PeriodProgress.COMPLETE
            // En el modo de selección se ven todas las asignaturas.
            val expanded = selection != null || (defaultExpanded xor (index in toggled))
            val continues = index < lastIndex
            item(key = "section-$index") {
                TimelineRow(dot = section.progress, lineAbove = index > 0, lineBelow = continues || expanded, modifier = width) {
                    SectionCard(
                        section = section,
                        expanded = expanded,
                        onToggleExpanded = { toggled = if (index in toggled) toggled - index else toggled + index }.takeIf { selection == null },
                        selection = selection,
                        onToggleSection = { selectionActions.onToggleSection(index) },
                    )
                }
            }
            if (expanded) {
                if (section.subjects.isEmpty()) {
                    item(key = "section-$index-empty") {
                        TimelineRow(dot = null, lineAbove = true, lineBelow = continues, modifier = width) {
                            Text(
                                text = stringResource(R.string.plan_section_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                itemsIndexed(section.subjects, key = { _, subject -> subject.curriculumSubjectId }) { subjectIndex, subject ->
                    TimelineRow(dot = null, lineAbove = true, lineBelow = continues || subjectIndex < section.subjects.lastIndex, modifier = width) {
                        if (selection == null) {
                            SubjectCard(subject, { onOpenSubject(subject.curriculumSubjectId) }, Modifier.fillMaxWidth())
                        } else {
                            SelectableSubjectCard(subject, subject.curriculumSubjectId in selection.selected, { selectionActions.onToggleSubject(subject.curriculumSubjectId) }, Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }
    }
}

/** Resumen del pensum (#4): programa, versión y avance con el anillo de progreso. */
@Composable
private fun PlanOverview(plan: CurriculumPlanUi, modifier: Modifier) {
    val spacing = UniFlowTheme.spacing
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    Card(modifier) {
        Column(Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                Box(Modifier.size(56.dp).actionGradient(MaterialTheme.shapes.medium), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_school), contentDescription = null, tint = BrandColors.White, modifier = Modifier.size(30.dp))
                }
                PlanHeader(plan, Modifier.weight(1f))
            }
            if (!plan.isEmpty) {
                val percent = (plan.approvedFraction * 100).toInt()
                val summary = pluralStringResource(R.plurals.home_progress_summary, plan.totalSubjects, percent, plan.approvedCount, plan.totalSubjects)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
                    ProgressRing(plan.approvedFraction, description = summary, size = 104.dp, strokeWidth = 10.dp) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(stringResource(R.string.home_progress_percent, percent), style = MaterialTheme.typography.titleLarge)
                            Text(stringResource(R.string.plan_overall_progress), style = MaterialTheme.typography.labelSmall, color = secondary)
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                        OverviewStat(R.drawable.ic_check_circle, UniFlowTheme.semantic.success, plan.approvedCount, R.string.home_stat_approved)
                        OverviewStat(R.drawable.ic_hourglass_empty, MaterialTheme.colorScheme.tertiary, plan.inProgressCount, R.string.home_stat_in_progress)
                        OverviewStat(R.drawable.ic_schedule, UniFlowTheme.semantic.warning, plan.totalSubjects - plan.approvedCount - plan.inProgressCount, R.string.home_stat_pending)
                    }
                }
            }
        }
    }
}

@Composable
private fun OverviewStat(@DrawableRes icon: Int, tint: Color, value: Int, @StringRes label: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(UniFlowTheme.spacing.xs)) {
        Icon(painterResource(icon), contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Text("$value", style = MaterialTheme.typography.titleMedium)
        Text(stringResource(label), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * Fila de la línea de tiempo: a la izquierda, el trazo vertical y (en los períodos) el punto de
 * estado; a la derecha, el contenido. El punto es decorativo: el estado va escrito en la tarjeta.
 */
@Composable
private fun TimelineRow(dot: PeriodProgress?, lineAbove: Boolean, lineBelow: Boolean, modifier: Modifier, content: @Composable () -> Unit) {
    val lineColor = MaterialTheme.colorScheme.outlineVariant
    Row(modifier.height(IntrinsicSize.Min)) {
        Box(Modifier.width(32.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val x = size.width / 2
                val stroke = 2.dp.toPx()
                if (lineAbove) drawLine(lineColor, Offset(x, -12.dp.toPx()), Offset(x, size.height / 2), stroke)
                if (lineBelow) drawLine(lineColor, Offset(x, size.height / 2), Offset(x, size.height + 12.dp.toPx()), stroke)
            }
            dot?.let { TimelineDot(it) }
        }
        Box(Modifier.weight(1f).padding(start = UniFlowTheme.spacing.xs)) { content() }
    }
}

@Composable
private fun TimelineDot(progress: PeriodProgress) {
    when (progress) {
        PeriodProgress.COMPLETE -> Box(Modifier.size(24.dp).clip(CircleShape).background(UniFlowTheme.semantic.success), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = BrandColors.White, modifier = Modifier.size(16.dp))
        }
        PeriodProgress.IN_PROGRESS -> Box(
            Modifier.size(20.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary)
                .border(4.dp, MaterialTheme.colorScheme.primaryContainer, CircleShape),
        )
        PeriodProgress.PARTIAL -> Box(Modifier.size(18.dp).clip(CircleShape).background(MaterialTheme.colorScheme.tertiary))
        PeriodProgress.PENDING, PeriodProgress.EMPTY -> Box(Modifier.size(16.dp).clip(CircleShape).background(MaterialTheme.colorScheme.outline))
    }
}

@Composable
private fun SectionCard(
    section: PlanSectionUi,
    expanded: Boolean,
    onToggleExpanded: (() -> Unit)?,
    selection: PlanSelectionState? = null,
    onToggleSection: () -> Unit = {},
) {
    val spacing = UniFlowTheme.spacing
    val current = section.progress == PeriodProgress.IN_PROGRESS
    val expandLabel = stringResource(if (expanded) R.string.plan_period_collapse else R.string.plan_period_expand)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (current) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.large) else Modifier)
            .then(
                if (onToggleExpanded != null) {
                    Modifier.clickable(onClickLabel = expandLabel, role = Role.Button, onClick = onToggleExpanded)
                } else {
                    Modifier
                },
            ),
    ) {
        Column(Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                // El nombre ocupa lo que necesita; la etiqueta va a su lado y la flecha al final.
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    Text(
                        text = section.periodName ?: stringResource(R.string.plan_unplaced_section),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f, fill = false).semantics { heading() },
                    )
                    PeriodPill(section.progress)
                }
                if (onToggleExpanded != null) {
                    Icon(
                        painterResource(R.drawable.ic_chevron_right),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.rotate(if (expanded) 90f else 0f),
                    )
                }
            }
            if (section.subjects.isNotEmpty()) {
                Text(
                    text = pluralStringResource(R.plurals.plan_section_approved, section.subjects.size, section.approvedCount, section.subjects.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val selectable = section.subjects.filter { it.isSelectable }.map { it.curriculumSubjectId }
            if (selection != null && selectable.isNotEmpty()) {
                val allSelected = selection.selected.containsAll(selectable)
                TextButton(onClick = onToggleSection) {
                    Text(stringResource(if (allSelected) R.string.plan_select_section_none else R.string.plan_select_section_all))
                }
            }
        }
    }
}

/** Estado del período con texto (no solo color). Un período vacío no muestra etiqueta. */
@Composable
private fun PeriodPill(progress: PeriodProgress) {
    val semantic = UniFlowTheme.semantic
    val scheme = MaterialTheme.colorScheme
    when (progress) {
        PeriodProgress.COMPLETE -> StatusPill(stringResource(R.string.plan_period_complete), semantic.successContainer, semantic.onSuccessContainer)
        PeriodProgress.IN_PROGRESS -> StatusPill(stringResource(R.string.plan_period_in_progress), scheme.primaryContainer, scheme.onPrimaryContainer)
        PeriodProgress.PARTIAL -> StatusPill(stringResource(R.string.plan_period_partial), scheme.tertiaryContainer, scheme.onTertiaryContainer)
        PeriodProgress.PENDING -> StatusPill(stringResource(R.string.plan_period_pending), scheme.surfaceVariant, scheme.onSurfaceVariant)
        PeriodProgress.EMPTY -> Unit
    }
}

/** Tarjeta en modo de selección: casilla accesible; las ya aprobadas se muestran deshabilitadas. */
@Composable
private fun SelectableSubjectCard(subject: SubjectRowUi, checked: Boolean, onToggle: () -> Unit, modifier: Modifier) {
    val spacing = UniFlowTheme.spacing
    Card(
        modifier = modifier.toggleable(value = checked, enabled = subject.isSelectable, role = Role.Checkbox, onValueChange = { onToggle() }),
    ) {
        Row(Modifier.padding(spacing.sm), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
            Checkbox(checked = checked, onCheckedChange = null, enabled = subject.isSelectable)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                Text(subject.name, style = MaterialTheme.typography.titleSmall)
                if (subject.transferred) TransferredLabel() else subject.status?.let { AttemptStatusLabel(it) }
            }
        }
    }
}

@Composable
private fun SubjectCard(subject: SubjectRowUi, onClick: () -> Unit, modifier: Modifier) {
    val spacing = UniFlowTheme.spacing
    Card(onClick = onClick, modifier = modifier) {
        Column(Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
            Text(subject.name, style = MaterialTheme.typography.titleSmall)
            // Solo las cursadas muestran estado: marcar todas como "pendiente" sería ruido.
            if (subject.transferred) TransferredLabel() else subject.status?.let { AttemptStatusLabel(it) }
            subject.code?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                text = if (subject.requirementAlternatives == 0) {
                    stringResource(R.string.plan_no_requirements)
                } else {
                    pluralStringResource(R.plurals.plan_requirement_alternatives, subject.requirementAlternatives, subject.requirementAlternatives)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Preview(name = "Plan · claro", showBackground = true)
@Composable
private fun PlanLightPreview() {
    UniFlowTheme(darkTheme = false) {
        CurriculumPlanContent(
            state = CurriculumPlanUiState.Content(
                CurriculumPlanUi(
                    "Ingeniería de Sistemas", "Pensum 2024", "2024",
                    listOf(
                        PlanSectionUi("Semestre 1", listOf(SubjectRowUi("1", "Programación I", "INF-101", 0, AttemptStatus.PASSED), SubjectRowUi("2", "Matemática I", null, 0))),
                        PlanSectionUi("Semestre 2", listOf(SubjectRowUi("3", "Programación II", null, 2, AttemptStatus.IN_PROGRESS), SubjectRowUi("4", "Seminario", null, 1))),
                    ),
                ),
            ),
            actionState = PlanActionState(), onBack = {}, onOpenSubject = {}, onCreatePersonal = {}, onRetry = {},
        )
    }
}

@Preview(name = "Plan · oscuro · sin pensum", showBackground = true)
@Composable
private fun PlanDarkNoCurriculumPreview() {
    UniFlowTheme(darkTheme = true) {
        CurriculumPlanContent(
            state = CurriculumPlanUiState.NoCurriculum("p", "Ingeniería"),
            actionState = PlanActionState(), onBack = {}, onOpenSubject = {}, onCreatePersonal = {}, onRetry = {},
        )
    }
}
