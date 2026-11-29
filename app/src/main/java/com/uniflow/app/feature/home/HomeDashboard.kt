package com.uniflow.app.feature.home

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.component.IconCircle
import com.uniflow.app.core.designsystem.component.StatusPill
import com.uniflow.app.core.designsystem.component.formatMinute
import com.uniflow.app.core.designsystem.component.rememberDateFormatter
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import com.uniflow.app.domain.usecase.dashboard.Dashboard
import com.uniflow.app.domain.usecase.organization.ExamItem
import com.uniflow.app.domain.usecase.organization.TaskItem
import com.uniflow.app.domain.usecase.schedule.ScheduleEntry
import com.uniflow.app.feature.schedule.entryName
import com.uniflow.app.feature.schedule.timeRange
import java.time.LocalDate

/*
 * Panel del programa actual (#42) con el diseño de #4: acciones rápidas en color y una sola lista
 * de próximos eventos (clases de hoy, tareas y exámenes) con su tipo en una etiqueta de texto.
 */

private enum class QuickTone { GREEN, BLUE, VIOLET, INDIGO }

private data class QuickAction(@DrawableRes val icon: Int, @StringRes val label: Int, val tone: QuickTone, val onClick: () -> Unit)

/** Accesos a las secciones que no están en la barra inferior, en dos columnas. */
@Composable
internal fun QuickActions(actions: HomeActions) {
    val spacing = UniFlowTheme.spacing
    val items = listOf(
        QuickAction(R.drawable.ic_event, R.string.home_open_schedule, QuickTone.GREEN, actions.onOpenSchedule),
        QuickAction(R.drawable.ic_assignment, R.string.home_open_organization, QuickTone.BLUE, actions.onOpenOrganization),
        QuickAction(R.drawable.ic_fact_check, R.string.home_open_eligibility, QuickTone.VIOLET, actions.onOpenEligibility),
        QuickAction(R.drawable.ic_view_timeline, R.string.home_open_periods, QuickTone.INDIGO, actions.onOpenPeriods),
    )
    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
        Text(stringResource(R.string.home_quick_actions), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        items.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                row.forEach { item -> QuickTile(item, Modifier.weight(1f)) }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun QuickTile(item: QuickAction, modifier: Modifier) {
    val spacing = UniFlowTheme.spacing
    val (container, content) = when (item.tone) {
        QuickTone.GREEN -> UniFlowTheme.semantic.successContainer to UniFlowTheme.semantic.onSuccessContainer
        QuickTone.BLUE -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        QuickTone.VIOLET -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        QuickTone.INDIGO -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
    }
    Row(
        modifier
            .heightIn(min = 64.dp)
            .clip(MaterialTheme.shapes.large)
            .background(container)
            .clickable(role = Role.Button, onClick = item.onClick)
            .padding(horizontal = spacing.sm, vertical = spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
    ) {
        Icon(painterResource(item.icon), contentDescription = null, tint = content, modifier = Modifier.size(24.dp))
        Text(stringResource(item.label), style = MaterialTheme.typography.labelLarge, color = content, modifier = Modifier.weight(1f))
    }
}

/** Un evento de la lista: su tipo siempre va escrito en la etiqueta, no solo en el color. */
private sealed interface UpcomingEvent {
    val sortDate: LocalDate
    val sortMinute: Int

    data class Class(val entry: ScheduleEntry, override val sortDate: LocalDate) : UpcomingEvent {
        override val sortMinute get() = entry.block.startMinute
    }

    data class Task(val item: TaskItem) : UpcomingEvent {
        override val sortDate: LocalDate get() = item.task.dueDate ?: LocalDate.MAX
        override val sortMinute get() = item.task.dueMinute ?: Int.MAX_VALUE
    }

    data class Exam(val item: ExamItem) : UpcomingEvent {
        override val sortDate: LocalDate get() = item.exam.date ?: LocalDate.MAX
        override val sortMinute get() = item.exam.startMinute ?: Int.MAX_VALUE
    }
}

/** Clases de hoy, tareas (vencidas y próximas) y exámenes próximos, por fecha y hora. */
@Composable
internal fun UpcomingEvents(dashboard: Dashboard, state: HomeUiState, actions: HomeActions) {
    val spacing = UniFlowTheme.spacing
    val events = (
        dashboard.todayClasses.map { UpcomingEvent.Class(it, dashboard.today) } +
            (dashboard.overdueTasks + dashboard.upcomingTasks).map { UpcomingEvent.Task(it) } +
            dashboard.upcomingExams.map { UpcomingEvent.Exam(it) }
        ).sortedWith(compareBy({ it.sortDate }, { it.sortMinute }))
    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.home_events_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).semantics { heading() })
            TextButton(onClick = actions.onOpenOrganization) {
                Text(stringResource(R.string.home_see_all))
                Icon(painterResource(R.drawable.ic_arrow_forward), contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
        Card(Modifier.fillMaxWidth()) {
            if (events.isEmpty()) {
                Text(
                    stringResource(if (dashboard.currentPeriodName == null) R.string.home_events_empty_no_period else R.string.home_events_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(spacing.md),
                )
            }
            events.forEachIndexed { index, event ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = spacing.md))
                when (event) {
                    is UpcomingEvent.Class -> ClassRow(event.entry, actions)
                    is UpcomingEvent.Task -> TaskRow(event.item, dashboard.today, event.item.task.id !in state.updatingTasks, actions)
                    is UpcomingEvent.Exam -> ExamRow(event.item, dashboard.today, actions)
                }
            }
            if (dashboard.otherPendingTasks > 0) {
                Text(
                    pluralStringResource(R.plurals.home_tasks_more, dashboard.otherPendingTasks, dashboard.otherPendingTasks),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = spacing.md, vertical = spacing.sm),
                )
            }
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
private fun EventRow(
    leading: @Composable () -> Unit,
    title: String,
    subtitle: String,
    kind: String,
    kindContainer: Color,
    kindContent: Color,
    onClick: () -> Unit,
    warning: String? = null,
) {
    val spacing = UniFlowTheme.spacing
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = spacing.md, vertical = spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        leading()
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            warning?.let { Text("⚠ $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
        }
        StatusPill(kind, kindContainer, kindContent)
    }
}

@Composable
private fun ClassRow(entry: ScheduleEntry, actions: HomeActions) {
    val block = entry.block
    val subtitle = listOfNotNull(
        stringResource(R.string.organization_date_time, stringResource(R.string.organization_today), timeRange(block.startMinute, block.endMinute)),
        block.location,
    ).joinToString(" · ")
    EventRow(
        leading = { IconCircle(R.drawable.ic_menu_book, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer) },
        title = entryName(entry),
        subtitle = subtitle,
        kind = stringResource(R.string.event_kind_class),
        kindContainer = MaterialTheme.colorScheme.primaryContainer,
        kindContent = MaterialTheme.colorScheme.onPrimaryContainer,
        onClick = actions.onOpenSchedule,
        warning = stringResource(R.string.home_today_conflict).takeIf { entry.conflictsWith.isNotEmpty() },
    )
}

@Composable
private fun TaskRow(item: TaskItem, today: LocalDate, enabled: Boolean, actions: HomeActions) {
    val task = item.task
    val label = stringResource(R.string.organization_mark_done, task.title)
    val semantic = UniFlowTheme.semantic
    val due = task.dueDate?.let { stringResource(R.string.organization_due, whenText(it, task.dueMinute, today)) }
    EventRow(
        leading = {
            // La casilla ocupa el lugar del icono: completar sigue disponible desde Inicio (#42).
            Box(Modifier.size(44.dp).clip(MaterialTheme.shapes.medium).background(semantic.successContainer), contentAlignment = Alignment.Center) {
                Checkbox(
                    checked = task.isDone,
                    onCheckedChange = { actions.onToggleTask(task.id, it) },
                    enabled = enabled,
                    colors = CheckboxDefaults.colors(checkedColor = semantic.success, uncheckedColor = semantic.onSuccessContainer),
                    modifier = Modifier.semantics { contentDescription = label },
                )
            }
        },
        title = task.title,
        subtitle = listOfNotNull(item.subjectName, due).joinToString(" · "),
        kind = stringResource(R.string.event_kind_task),
        kindContainer = semantic.successContainer,
        kindContent = semantic.onSuccessContainer,
        onClick = actions.onOpenOrganization,
        warning = stringResource(R.string.organization_overdue).takeIf { item.overdue },
    )
}

@Composable
private fun ExamRow(item: ExamItem, today: LocalDate, actions: HomeActions) {
    val exam = item.exam
    EventRow(
        leading = { IconCircle(R.drawable.ic_quiz, MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer) },
        title = exam.title,
        subtitle = listOfNotNull(item.subjectName, exam.date?.let { whenText(it, exam.startMinute, today) }, exam.location).joinToString(" · "),
        kind = stringResource(R.string.event_kind_exam),
        kindContainer = MaterialTheme.colorScheme.tertiaryContainer,
        kindContent = MaterialTheme.colorScheme.onTertiaryContainer,
        onClick = actions.onOpenOrganization,
    )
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
