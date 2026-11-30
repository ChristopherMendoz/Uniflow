package com.uniflow.app.feature.organization

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.component.EmptyState
import com.uniflow.app.core.designsystem.component.ErrorState
import com.uniflow.app.core.designsystem.component.LoadingState
import com.uniflow.app.core.designsystem.component.StateAction
import com.uniflow.app.core.designsystem.component.formatMinute
import com.uniflow.app.core.designsystem.component.rememberDateFormatter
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
                title = { Text(stringResource(R.string.organization_title)) },
                navigationIcon = {
                    IconButton(onClick = actions.onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
        floatingActionButton = {
            if (state is OrganizationUiState.Content) {
                ExtendedFloatingActionButton(
                    onClick = { actions.onOpenForm(state.overview.programId, if (tasks) OrganizationKind.TASK else OrganizationKind.EXAM, null) },
                    icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null) },
                    text = { Text(stringResource(if (tasks) R.string.organization_add_task else R.string.organization_add_exam)) },
                )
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
            is OrganizationUiState.Content -> Column(contentModifier) {
                PrimaryTabRow(selectedTabIndex = viewState.tab.ordinal) {
                    OrganizationTab.entries.forEach { tab ->
                        Tab(
                            selected = viewState.tab == tab,
                            onClick = { actions.onSelectTab(tab) },
                            text = { Text(stringResource(if (tab == OrganizationTab.TASKS) R.string.organization_tab_tasks else R.string.organization_tab_exams)) },
                        )
                    }
                }
                OrganizationList(state.overview, viewState, actions)
            }
        }
    }
}

@Composable
private fun OrganizationList(overview: OrganizationOverview, viewState: OrganizationViewState, actions: OrganizationActions) {
    val spacing = UniFlowTheme.spacing
    val itemModifier = Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = spacing.md, end = spacing.md, top = spacing.md, bottom = spacing.huge + spacing.huge),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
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
        if (viewState.tab == OrganizationTab.TASKS) {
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

@Composable
private fun TaskCard(item: TaskItem, today: LocalDate, enabled: Boolean, actions: OrganizationActions, modifier: Modifier, onClick: () -> Unit) {
    val spacing = UniFlowTheme.spacing
    val task = item.task
    val toggleLabel = stringResource(if (task.isDone) R.string.organization_mark_pending else R.string.organization_mark_done, task.title)
    Card(onClick = onClick, modifier = modifier) {
        Row(Modifier.padding(spacing.xs), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = task.isDone,
                onCheckedChange = { actions.onToggleDone(task.id, it) },
                enabled = enabled,
                modifier = Modifier.semantics { contentDescription = toggleLabel },
            )
            Column(Modifier.weight(1f).padding(vertical = spacing.xs), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                Text(
                    task.title,
                    style = MaterialTheme.typography.bodyLarge,
                    textDecoration = if (task.isDone) TextDecoration.LineThrough else null,
                )
                subjectText(item.subjectName, item.hasSubject)?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                val details = listOfNotNull(
                    task.dueDate?.let { stringResource(R.string.organization_due, whenText(it, task.dueMinute, today)) },
                    stringResource(task.priority.labelRes).takeIf { !task.isDone },
                    task.reminder?.takeIf { !task.isDone && task.dueDate != null }?.let { stringResource(R.string.reminder_summary, stringResource(it.labelRes)) },
                )
                if (details.isNotEmpty()) {
                    Text(
                        details.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (item.overdue) {
                    Text("⚠ ${stringResource(R.string.organization_overdue)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun ExamCard(item: ExamItem, today: LocalDate, modifier: Modifier, onClick: () -> Unit) {
    val spacing = UniFlowTheme.spacing
    val exam = item.exam
    Card(onClick = onClick, modifier = modifier) {
        Column(Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
            Text(exam.title, style = MaterialTheme.typography.bodyLarge)
            subjectText(item.subjectName, item.hasSubject)?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            val details = listOfNotNull(
                exam.date?.let { whenText(it, exam.startMinute, today) },
                exam.location,
                exam.reminder?.takeIf { exam.date != null && !exam.isPast(today) }?.let { stringResource(R.string.reminder_summary, stringResource(it.labelRes)) },
            )
            if (details.isNotEmpty()) {
                Text(details.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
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
