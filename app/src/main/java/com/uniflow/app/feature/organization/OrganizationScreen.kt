package com.uniflow.app.feature.organization

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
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
import com.uniflow.app.core.designsystem.component.rememberDateFormatter
import com.uniflow.app.core.designsystem.theme.BrandColors
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import com.uniflow.app.domain.model.ReminderOffset
import com.uniflow.app.domain.model.TaskPriority
import com.uniflow.app.domain.usecase.organization.ExamItem
import com.uniflow.app.domain.usecase.organization.OrganizationOverview
import com.uniflow.app.domain.usecase.organization.TaskItem
import com.uniflow.app.feature.organization.form.OrganizationKind
import java.time.LocalDate

data class OrganizationActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onSelectTab: (OrganizationTab) -> Unit = {},
    val onToggleDone: (taskId: String, done: Boolean) -> Unit = { _, _ -> },
    /** [itemId] `null` = nuevo. */
    val onOpenForm: (programId: String, kind: OrganizationKind, itemId: String?) -> Unit = { _, _, _ -> },
)

@Composable
fun OrganizationScreen(
    onBack: () -> Unit,
    onOpenForm: (programId: String, kind: OrganizationKind, itemId: String?) -> Unit,
    viewModel: OrganizationViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val viewState by viewModel.viewState.collectAsStateWithLifecycle()
    OrganizationContent(
        state = state,
        viewState = viewState,
        actions = OrganizationActions(
            onBack = onBack,
            onRetry = viewModel::retry,
            onSelectTab = viewModel::selectTab,
            onToggleDone = viewModel::setDone,
            onOpenForm = onOpenForm,
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrganizationContent(state: OrganizationUiState, viewState: OrganizationViewState, actions: OrganizationActions, modifier: Modifier = Modifier) {
    val tasks = viewState.tab == OrganizationTab.TASKS
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(UniFlowTheme.spacing.sm)) {
                        IconCircle(
                            R.drawable.ic_assignment,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            size = 40.dp,
                        )
                        Column {
                            Text(stringResource(R.string.organization_title), style = MaterialTheme.typography.titleLarge)
                            Text(
                                stringResource(R.string.organization_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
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
            if (state is OrganizationUiState.Content) {
                FloatingActionButton(
                    onClick = { actions.onOpenForm(state.overview.programId, if (tasks) OrganizationKind.TASK else OrganizationKind.EXAM, null) },
                    shape = CircleShape,
                    containerColor = BrandColors.ElectricBlue,
                    contentColor = Color.White,
                ) {
                    Icon(
                        painterResource(R.drawable.ic_add),
                        contentDescription = stringResource(if (tasks) R.string.organization_add_task else R.string.organization_add_exam),
                    )
                }
            }
        },
    ) { innerPadding ->
        val contentModifier = Modifier.fillMaxSize().padding(innerPadding)
        when (state) {
            OrganizationUiState.Loading -> LoadingState(modifier = contentModifier)
            OrganizationUiState.Error -> ErrorState(
                title = stringResource(R.string.plan_error_title),
                message = stringResource(R.string.organization_error),
                onRetry = actions.onRetry,
                modifier = contentModifier,
            )
            OrganizationUiState.NoActiveProgram -> EmptyState(
                title = stringResource(R.string.plan_no_program_title),
                message = stringResource(R.string.plan_no_program_message),
                action = StateAction(stringResource(R.string.action_back), actions.onBack),
                modifier = contentModifier,
            )
            is OrganizationUiState.Content -> OrganizationList(state.overview, viewState, actions, contentModifier)
        }
    }
}

@Composable
private fun OrganizationList(overview: OrganizationOverview, viewState: OrganizationViewState, actions: OrganizationActions, modifier: Modifier) {
    val spacing = UniFlowTheme.spacing
    val itemModifier = Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth()
    val tasks = viewState.tab == OrganizationTab.TASKS
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(start = spacing.md, end = spacing.md, top = spacing.xs, bottom = spacing.huge + spacing.huge),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item(key = "tabs") { TabPills(viewState.tab, actions, itemModifier) }
        item(key = "stats") { StatTiles(overview, tasks, itemModifier) }
        val next = OrganizationSummary.nextExam(overview)
        if (next != null) {
            item(key = "next-exam") {
                NextExamCard(next, overview.today, itemModifier) { actions.onOpenForm(overview.programId, OrganizationKind.EXAM, next.item.exam.id) }
            }
        }
        if (viewState.toggleFailed) {
            item {
                Text(
                    stringResource(R.string.organization_toggle_failed),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = itemModifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
        if (tasks) {
            if (!overview.hasTasks) {
                item { EmptyText(stringResource(R.string.organization_tasks_empty), itemModifier) }
            }
            taskSection(R.string.organization_section_overdue, overview.overdueTasks, overview, viewState, actions, itemModifier)
            taskSection(R.string.organization_section_upcoming, overview.upcomingTasks, overview, viewState, actions, itemModifier)
            taskSection(R.string.organization_section_undated, overview.undatedTasks, overview, viewState, actions, itemModifier)
            taskSection(R.string.organization_section_done, overview.doneTasks, overview, viewState, actions, itemModifier)
        } else {
            if (!overview.hasExams) {
                item { EmptyText(stringResource(R.string.organization_exams_empty), itemModifier) }
            }
            examSection(R.string.organization_section_upcoming, overview.upcomingExams, overview, actions, itemModifier)
            examSection(R.string.organization_section_undated, overview.undatedExams, overview, actions, itemModifier)
            examSection(R.string.organization_section_past, overview.pastExams, overview, actions, itemModifier)
        }
    }
}

/** Pestañas en forma de píldora: la elegida con el degradado de acción. */
@Composable
private fun TabPills(selected: OrganizationTab, actions: OrganizationActions, modifier: Modifier) {
    val shape = CircleShape
    Row(
        modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(UniFlowTheme.spacing.xxs)
            .selectableGroup(),
    ) {
        OrganizationTab.entries.forEach { tab ->
            val isSelected = tab == selected
            val color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
            Row(
                Modifier
                    .weight(1f)
                    .heightIn(min = UniFlowTheme.spacing.minTouchTarget)
                    .then(if (isSelected) Modifier.actionGradient(shape) else Modifier.clip(shape))
                    .selectable(selected = isSelected, onClick = { actions.onSelectTab(tab) }, role = Role.Tab)
                    .padding(horizontal = UniFlowTheme.spacing.xs, vertical = UniFlowTheme.spacing.xs),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painterResource(if (tab == OrganizationTab.TASKS) R.drawable.ic_assignment else R.drawable.ic_quiz),
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(UniFlowTheme.spacing.xs))
                Text(
                    stringResource(if (tab == OrganizationTab.TASKS) R.string.organization_tab_tasks else R.string.organization_tab_exams),
                    style = MaterialTheme.typography.labelLarge,
                    color = color,
                    // Con la fuente al máximo el texto pasa a otra línea en vez de recortarse.
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
        }
    }
}

private data class Stat(@DrawableRes val icon: Int, val label: Int, val value: Int, val color: Color)

/** Fichas con los totales de la pestaña elegida. */
@Composable
private fun StatTiles(overview: OrganizationOverview, tasks: Boolean, modifier: Modifier) {
    val semantic = UniFlowTheme.semantic
    val primary = MaterialTheme.colorScheme.primary
    val stats = if (tasks) {
        val counts = OrganizationSummary.taskCounts(overview)
        listOf(
            Stat(R.drawable.ic_assignment, R.string.organization_stat_total, counts.total, primary),
            Stat(R.drawable.ic_hourglass_empty, R.string.organization_stat_pending, counts.pending, semantic.warning),
            Stat(R.drawable.ic_check_circle, R.string.organization_stat_done, counts.done, semantic.success),
            Stat(R.drawable.ic_event, R.string.organization_stat_overdue, counts.overdue, MaterialTheme.colorScheme.error),
        )
    } else {
        val counts = OrganizationSummary.examCounts(overview)
        listOf(
            Stat(R.drawable.ic_quiz, R.string.organization_stat_total, counts.total, primary),
            Stat(R.drawable.ic_event, R.string.organization_stat_upcoming, counts.pending, MaterialTheme.colorScheme.tertiary),
            Stat(R.drawable.ic_check_circle, R.string.organization_stat_past, counts.done, semantic.success),
        )
    }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(UniFlowTheme.spacing.xs)) {
        stats.forEach { stat -> StatTile(stat, Modifier.weight(1f)) }
    }
}

@Composable
private fun StatTile(stat: Stat, modifier: Modifier) {
    val label = stringResource(stat.label)
    val description = stringResource(R.string.organization_stat_description, label, stat.value)
    Card(modifier.clearAndSetSemantics { contentDescription = description }, shape = MaterialTheme.shapes.large) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = UniFlowTheme.spacing.sm, horizontal = UniFlowTheme.spacing.xxs),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(UniFlowTheme.spacing.xxs),
        ) {
            IconCircle(stat.icon, containerColor = stat.color.copy(alpha = 0.2f), contentColor = stat.color, size = 36.dp)
            Text(stat.value.toString(), style = MaterialTheme.typography.titleLarge)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun countdownText(daysUntil: Long): String = when (daysUntil) {
    0L -> stringResource(R.string.organization_countdown_today)
    1L -> stringResource(R.string.organization_countdown_tomorrow)
    else -> pluralStringResource(R.plurals.organization_countdown_days, daysUntil.toInt(), daysUntil.toInt())
}

/** El examen fechado más cercano y cuánto falta. */
@Composable
private fun NextExamCard(next: NextExam, today: LocalDate, modifier: Modifier, onClick: () -> Unit) {
    val spacing = UniFlowTheme.spacing
    val exam = next.item.exam
    Card(onClick = onClick, modifier = modifier, shape = MaterialTheme.shapes.large) {
        Row(
            Modifier.padding(spacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            IconCircle(R.drawable.ic_quiz, containerColor = MaterialTheme.colorScheme.tertiaryContainer, contentColor = MaterialTheme.colorScheme.onTertiaryContainer)
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.organization_next_exam), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(exam.title, style = MaterialTheme.typography.titleMedium)
                val details = listOfNotNull(subjectText(next.item.subjectName, next.item.hasSubject), exam.date?.let { whenText(it, exam.startMinute, today) })
                Text(details.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            StatusPill(countdownText(next.daysUntil), MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
        }
    }
}

@Composable
private fun EmptyText(text: String, modifier: Modifier) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)
}

private fun LazyListScope.sectionHeader(title: Int, key: String, modifier: Modifier) {
    item(key = key) {
        Text(
            stringResource(title),
            style = MaterialTheme.typography.titleMedium,
            modifier = modifier.padding(top = UniFlowTheme.spacing.xs).semantics { heading() },
        )
    }
}

private fun LazyListScope.taskSection(
    title: Int,
    items: List<TaskItem>,
    overview: OrganizationOverview,
    viewState: OrganizationViewState,
    actions: OrganizationActions,
    modifier: Modifier,
) {
    if (items.isEmpty()) return
    sectionHeader(title, "task-header-$title", modifier)
    items(items, key = { "task-${it.task.id}" }) { item ->
        TaskCard(item, overview.today, item.task.id !in viewState.updating, actions, modifier) {
            actions.onOpenForm(overview.programId, OrganizationKind.TASK, item.task.id)
        }
    }
}

private fun LazyListScope.examSection(title: Int, items: List<ExamItem>, overview: OrganizationOverview, actions: OrganizationActions, modifier: Modifier) {
    if (items.isEmpty()) return
    sectionHeader(title, "exam-header-$title", modifier)
    items(items, key = { "exam-${it.exam.id}" }) { item ->
        ExamCard(item, overview.today, modifier) { actions.onOpenForm(overview.programId, OrganizationKind.EXAM, item.exam.id) }
    }
}

/** «Hoy», «Mañana» o la fecha, con la hora si la tiene. */
@Composable
private fun whenText(date: LocalDate, minute: Int?, today: LocalDate): String {
    val formatter = rememberDateFormatter()
    val day = when (date) {
        today -> stringResource(R.string.organization_today)
        today.plusDays(1) -> stringResource(R.string.organization_tomorrow)
        else -> formatter.format(date)
    }
    return if (minute == null) day else stringResource(R.string.organization_date_time, day, formatMinute(minute))
}

@Composable
private fun subjectText(name: String?, hasSubject: Boolean): String? = when {
    name != null -> name
    hasSubject -> stringResource(R.string.schedule_subject_missing)
    else -> null
}

/** Color de una tarea: vencida en rojo, completada apagada y, si no, el de su prioridad. */
@Composable
private fun taskAccent(item: TaskItem): Color = when {
    item.task.isDone -> MaterialTheme.colorScheme.outline
    item.overdue -> MaterialTheme.colorScheme.error
    else -> when (item.task.priority) {
        TaskPriority.HIGH -> MaterialTheme.colorScheme.tertiary
        TaskPriority.MEDIUM -> MaterialTheme.colorScheme.primary
        TaskPriority.LOW -> UniFlowTheme.semantic.success
    }
}

/** Tarjeta con barra lateral de color, icono y contenido, como en el horario. */
@Composable
private fun AccentCard(accent: Color, @DrawableRes icon: Int, onClick: () -> Unit, modifier: Modifier, content: @Composable RowScope.() -> Unit) {
    val spacing = UniFlowTheme.spacing
    Card(onClick = onClick, modifier = modifier, shape = MaterialTheme.shapes.large) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(5.dp).fillMaxHeight().background(accent))
            Row(
                Modifier.weight(1f).padding(start = spacing.sm, top = spacing.sm, bottom = spacing.sm, end = spacing.xxs),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconCircle(icon, containerColor = accent.copy(alpha = 0.2f), contentColor = accent, size = 40.dp)
                content()
            }
        }
    }
}

@Composable
private fun DateLine(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(UniFlowTheme.spacing.xxs)) {
        Icon(painterResource(R.drawable.ic_calendar_month), contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun TaskCard(item: TaskItem, today: LocalDate, enabled: Boolean, actions: OrganizationActions, modifier: Modifier, onClick: () -> Unit) {
    val spacing = UniFlowTheme.spacing
    val task = item.task
    val toggleLabel = stringResource(if (task.isDone) R.string.organization_mark_pending else R.string.organization_mark_done, task.title)
    val accent = taskAccent(item)
    AccentCard(accent, R.drawable.ic_assignment, onClick, modifier) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                Text(
                    task.title,
                    style = MaterialTheme.typography.titleMedium,
                    textDecoration = if (task.isDone) TextDecoration.LineThrough else null,
                    modifier = Modifier.weight(1f),
                )
                when {
                    item.overdue -> StatusPill(stringResource(R.string.organization_overdue), MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
                    !task.isDone -> StatusPill(stringResource(task.priority.shortLabelRes), accent.copy(alpha = 0.22f), MaterialTheme.colorScheme.onSurface)
                }
            }
            subjectText(item.subjectName, item.hasSubject)?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            task.dueDate?.let { DateLine(stringResource(R.string.organization_due, whenText(it, task.dueMinute, today))) }
            task.reminder?.takeIf { !task.isDone && task.dueDate != null }?.let {
                Text(stringResource(R.string.reminder_summary, stringResource(it.labelRes)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Checkbox(
            checked = task.isDone,
            onCheckedChange = { actions.onToggleDone(task.id, it) },
            enabled = enabled,
            modifier = Modifier.semantics { contentDescription = toggleLabel },
        )
    }
}

@Composable
private fun ExamCard(item: ExamItem, today: LocalDate, modifier: Modifier, onClick: () -> Unit) {
    val spacing = UniFlowTheme.spacing
    val exam = item.exam
    val past = exam.isPast(today)
    val accent = if (past) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.tertiary
    AccentCard(accent, R.drawable.ic_quiz, onClick, modifier.heightIn(min = spacing.minTouchTarget)) {
        Column(Modifier.weight(1f).padding(end = spacing.xs), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
            Text(exam.title, style = MaterialTheme.typography.titleMedium)
            subjectText(item.subjectName, item.hasSubject)?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            exam.date?.let { DateLine(whenText(it, exam.startMinute, today)) }
            exam.location?.let { location ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                    Icon(painterResource(R.drawable.ic_place), contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(location, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            exam.reminder?.takeIf { exam.date != null && !past }?.let {
                Text(stringResource(R.string.reminder_summary, stringResource(it.labelRes)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

val TaskPriority.labelRes: Int
    get() = when (this) {
        TaskPriority.LOW -> R.string.organization_priority_low
        TaskPriority.MEDIUM -> R.string.organization_priority_medium
        TaskPriority.HIGH -> R.string.organization_priority_high
    }

val TaskPriority.shortLabelRes: Int
    get() = when (this) {
        TaskPriority.LOW -> R.string.organization_priority_low_short
        TaskPriority.MEDIUM -> R.string.organization_priority_medium_short
        TaskPriority.HIGH -> R.string.organization_priority_high_short
    }

val ReminderOffset.labelRes: Int
    get() = when (this) {
        ReminderOffset.AT_TIME -> R.string.reminder_at_time
        ReminderOffset.HOUR_BEFORE -> R.string.reminder_hour_before
        ReminderOffset.DAY_BEFORE -> R.string.reminder_day_before
        ReminderOffset.WEEK_BEFORE -> R.string.reminder_week_before
    }
