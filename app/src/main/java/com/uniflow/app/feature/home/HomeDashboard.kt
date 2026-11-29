package com.uniflow.app.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.component.formatMinute
import com.uniflow.app.core.designsystem.component.rememberDateFormatter
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import com.uniflow.app.domain.usecase.dashboard.Dashboard
import com.uniflow.app.domain.usecase.organization.ExamItem
import com.uniflow.app.domain.usecase.organization.TaskItem
import com.uniflow.app.feature.schedule.dayName
import com.uniflow.app.feature.schedule.entryName
import com.uniflow.app.feature.schedule.timeRange
import java.time.LocalDate

/* Panel del programa actual (#42): clases de hoy, tareas y exámenes próximos, con datos reales. */

@Composable
internal fun DashboardSections(dashboard: Dashboard, state: HomeUiState, actions: HomeActions) {
    TodayClassesCard(dashboard, actions)
    TasksCard(dashboard, state, actions)
    ExamsCard(dashboard, actions)
}

@Composable
private fun SectionCard(title: String, onSeeAll: () -> Unit, content: @Composable () -> Unit) {
    val spacing = UniFlowTheme.spacing
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).semantics { heading() })
                TextButton(onClick = onSeeAll) { Text(stringResource(R.string.home_see_all)) }
            }
            content()
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun TodayClassesCard(dashboard: Dashboard, actions: HomeActions) {
    SectionCard(stringResource(R.string.home_today_title, dayName(dashboard.today.dayOfWeek)), actions.onOpenSchedule) {
        when {
            dashboard.currentPeriodName == null -> Hint(stringResource(R.string.home_today_no_period))
            dashboard.todayClasses.isEmpty() -> Hint(stringResource(R.string.home_today_empty, dashboard.currentPeriodName))
            else -> dashboard.todayClasses.forEach { entry ->
                val block = entry.block
                val details = listOfNotNull(block.location, block.groupLabel?.let { stringResource(R.string.schedule_group, it) })
                Column {
                    Text("${timeRange(block.startMinute, block.endMinute)} · ${entryName(entry)}", style = MaterialTheme.typography.bodyLarge)
                    if (details.isNotEmpty()) {
                        Text(details.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (entry.conflictsWith.isNotEmpty()) {
                        Text("⚠ ${stringResource(R.string.home_today_conflict)}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun TasksCard(dashboard: Dashboard, state: HomeUiState, actions: HomeActions) {
    SectionCard(stringResource(R.string.organization_tab_tasks), actions.onOpenOrganization) {
        val tasks = dashboard.overdueTasks + dashboard.upcomingTasks
        if (tasks.isEmpty()) {
            Hint(stringResource(if (dashboard.otherPendingTasks > 0) R.string.home_tasks_only_undated else R.string.home_tasks_empty))
        }
        tasks.forEach { item -> TaskRow(item, dashboard.today, item.task.id !in state.updatingTasks, actions) }
        if (dashboard.otherPendingTasks > 0) {
            Hint(pluralStringResource(R.plurals.home_tasks_more, dashboard.otherPendingTasks, dashboard.otherPendingTasks))
        }
        if (state.taskToggleFailed) {
            Text(
                stringResource(R.string.organization_toggle_failed),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

@Composable
private fun TaskRow(item: TaskItem, today: LocalDate, enabled: Boolean, actions: HomeActions) {
    val task = item.task
    val label = stringResource(R.string.organization_mark_done, task.title)
    Row(Modifier.fillMaxWidth().heightIn(min = UniFlowTheme.spacing.minTouchTarget), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(
            checked = task.isDone,
            onCheckedChange = { actions.onToggleTask(task.id, it) },
            enabled = enabled,
            modifier = Modifier.semantics { contentDescription = label },
        )
        Column(Modifier.weight(1f)) {
            Text(task.title, style = MaterialTheme.typography.bodyLarge)
            val due = task.dueDate?.let { stringResource(R.string.organization_due, whenText(it, task.dueMinute, today)) }
            val line = listOfNotNull(item.subjectName, due).joinToString(" · ")
            if (line.isNotEmpty()) Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (item.overdue) {
                Text("⚠ ${stringResource(R.string.organization_overdue)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun ExamsCard(dashboard: Dashboard, actions: HomeActions) {
    SectionCard(stringResource(R.string.organization_tab_exams), actions.onOpenOrganization) {
        if (dashboard.upcomingExams.isEmpty()) Hint(stringResource(R.string.home_exams_empty))
        dashboard.upcomingExams.forEach { ExamRow(it, dashboard.today) }
    }
}

@Composable
private fun ExamRow(item: ExamItem, today: LocalDate) {
    val exam = item.exam
    Column(Modifier.padding(vertical = UniFlowTheme.spacing.xxs)) {
        Text(exam.title, style = MaterialTheme.typography.bodyLarge)
        val line = listOfNotNull(item.subjectName, exam.date?.let { whenText(it, exam.startMinute, today) }, exam.location).joinToString(" · ")
        if (line.isNotEmpty()) Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

/** Accesos a las secciones del programa en dos columnas (decisión del usuario). */
@Composable
internal fun Shortcuts(actions: HomeActions) {
    val spacing = UniFlowTheme.spacing
    val items = listOf(
        R.string.home_open_plan to actions.onOpenPlan,
        R.string.home_open_eligibility to actions.onOpenEligibility,
        R.string.home_open_planning to actions.onOpenPlanning,
        R.string.home_open_schedule to actions.onOpenSchedule,
        R.string.home_open_organization to actions.onOpenOrganization,
        R.string.home_open_periods to actions.onOpenPeriods,
    )
    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
        Text(stringResource(R.string.home_shortcuts_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        items.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                row.forEach { (label, onClick) ->
                    OutlinedCard(onClick = onClick, modifier = Modifier.weight(1f).heightIn(min = spacing.huge + spacing.md)) {
                        Text(
                            stringResource(label),
                            style = MaterialTheme.typography.labelLarge,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(spacing.md),
                        )
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}
