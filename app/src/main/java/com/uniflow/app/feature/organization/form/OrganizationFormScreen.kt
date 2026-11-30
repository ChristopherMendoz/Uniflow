package com.uniflow.app.feature.organization.form

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.component.CalendarDatePickerDialog
import com.uniflow.app.core.designsystem.component.ClockTimePickerDialog
import com.uniflow.app.core.designsystem.component.DateRow
import com.uniflow.app.core.designsystem.component.ErrorState
import com.uniflow.app.core.designsystem.component.LoadingState
import com.uniflow.app.core.designsystem.component.PrimaryButton
import com.uniflow.app.core.designsystem.component.SecondaryButton
import com.uniflow.app.core.designsystem.component.formatMinute
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import com.uniflow.app.core.notification.rememberNotificationPermission
import com.uniflow.app.core.designsystem.component.rememberDateFormatter
import com.uniflow.app.domain.model.ReminderOffset
import com.uniflow.app.domain.model.TaskPriority
import com.uniflow.app.feature.organization.labelRes
import androidx.compose.material3.FilterChip
import com.uniflow.app.domain.usecase.organization.OrganizationSubject
import com.uniflow.app.feature.organization.shortLabelRes
import java.time.LocalDate

data class OrganizationFormActions(
    val onTitleChange: (String) -> Unit = {},
    val onDetailsChange: (String) -> Unit = {},
    val onSubjectChange: (String?) -> Unit = {},
    val onDateChange: (LocalDate?) -> Unit = {},
    val onTimeChange: (Int?) -> Unit = {},
    val onPriorityChange: (TaskPriority) -> Unit = {},
    val onLocationChange: (String) -> Unit = {},
    val onReminderChange: (ReminderOffset?) -> Unit = {},
    /** Pide el permiso de notificaciones o abre sus ajustes. */
    val onRequestNotifications: () -> Unit = {},
    val onSave: () -> Unit = {},
    val onDelete: () -> Unit = {},
    val onRetryLoad: () -> Unit = {},
)

@Composable
fun OrganizationFormScreen(onClose: () -> Unit, viewModel: OrganizationFormViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnClose by rememberUpdatedState(onClose)
    LaunchedEffect(state.finished) { if (state.finished) currentOnClose() }
    val permission = rememberNotificationPermission()
    OrganizationFormContent(
        state = state,
        notificationsAllowed = permission.allowed,
        onClose = onClose,
        actions = OrganizationFormActions(
            onTitleChange = viewModel::onTitleChange,
            onDetailsChange = viewModel::onDetailsChange,
            onSubjectChange = viewModel::onSubjectChange,
            onDateChange = viewModel::onDateChange,
            onTimeChange = viewModel::onTimeChange,
            onPriorityChange = viewModel::onPriorityChange,
            onLocationChange = viewModel::onLocationChange,
            onReminderChange = { reminder ->
                viewModel.onReminderChange(reminder)
                // Se pide al elegir un recordatorio, no antes: así se entiende para qué sirve.
                if (reminder != null && !permission.allowed) permission.request()
            },
            onRequestNotifications = permission.request,
            onSave = viewModel::onSave,
            onDelete = viewModel::onDelete,
            onRetryLoad = viewModel::retryLoad,
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrganizationFormContent(
    state: OrganizationFormUiState,
    onClose: () -> Unit,
    actions: OrganizationFormActions,
    modifier: Modifier = Modifier,
    notificationsAllowed: Boolean = true,
) {
    var showDiscard by rememberSaveable { mutableStateOf(false) }
    var showDelete by rememberSaveable { mutableStateOf(false) }
    var pickingSubject by rememberSaveable { mutableStateOf(false) }
    var pickingDate by rememberSaveable { mutableStateOf(false) }
    var pickingTime by rememberSaveable { mutableStateOf(false) }
    val confirmBeforeLeaving = state.hasUnsavedChanges && !state.finished
    val requestClose = { if (confirmBeforeLeaving) showDiscard = true else onClose() }
    BackHandler(enabled = confirmBeforeLeaving) { showDiscard = true }
    val isTask = state.kind == OrganizationKind.TASK

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(
                            when {
                                isTask && state.isEdit -> R.string.organization_task_edit_title
                                isTask -> R.string.organization_task_new_title
                                state.isEdit -> R.string.organization_exam_edit_title
                                else -> R.string.organization_exam_new_title
                            },
                        ),
                    )
                },
                navigationIcon = {
                    IconButton(onClick = requestClose) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { innerPadding ->
        val contentModifier = Modifier.fillMaxSize().padding(innerPadding)
        when (state.load) {
            OrganizationFormLoad.LOADING -> LoadingState(modifier = contentModifier)
            OrganizationFormLoad.ERROR -> ErrorState(
                title = stringResource(R.string.plan_error_title),
                message = stringResource(R.string.organization_form_load_error),
                onRetry = actions.onRetryLoad,
                modifier = contentModifier,
            )
            OrganizationFormLoad.READY -> Fields(
                state = state,
                notificationsAllowed = notificationsAllowed,
                actions = actions,
                onPickSubject = { pickingSubject = true },
                onPickDate = { pickingDate = true },
                onPickTime = { pickingTime = true },
                onDeleteRequest = { showDelete = true },
                modifier = contentModifier,
            )
        }
    }

    if (pickingSubject) {
        SubjectDialog(state.subjects, state.fields.subjectId, onDismiss = { pickingSubject = false }) {
            actions.onSubjectChange(it)
            pickingSubject = false
        }
    }
    if (pickingDate) {
        CalendarDatePickerDialog(
            initial = state.fields.date,
            onDismiss = { pickingDate = false },
            onConfirm = { actions.onDateChange(it); pickingDate = false },
        )
    }
    if (pickingTime) {
        ClockTimePickerDialog(
            initial = state.fields.minute ?: DEFAULT_MINUTE,
            onDismiss = { pickingTime = false },
            onConfirm = { actions.onTimeChange(it); pickingTime = false },
        )
    }
    if (showDiscard) {
        AlertDialog(
            onDismissRequest = { showDiscard = false },
            title = { Text(stringResource(R.string.program_form_discard_dialog_title)) },
            text = { Text(stringResource(R.string.program_form_discard_dialog_message)) },
            confirmButton = {
                TextButton(onClick = { showDiscard = false; onClose() }) {
                    Text(stringResource(R.string.program_form_discard_confirm), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { showDiscard = false }) { Text(stringResource(R.string.program_form_keep_editing)) } },
        )
    }
    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text(stringResource(if (isTask) R.string.organization_task_delete_title else R.string.organization_exam_delete_title)) },
            text = { Text(stringResource(R.string.organization_delete_message)) },
            confirmButton = {
                TextButton(onClick = { showDelete = false; actions.onDelete() }) {
                    Text(stringResource(R.string.editor_delete_confirm), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { showDelete = false }) { Text(stringResource(R.string.dialog_cancel)) } },
        )
    }
}

/** Hora propuesta al elegir una hora por primera vez. */
private const val DEFAULT_MINUTE = 23 * 60 + 59

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Fields(
    state: OrganizationFormUiState,
    notificationsAllowed: Boolean,
    actions: OrganizationFormActions,
    onPickSubject: () -> Unit,
    onPickDate: () -> Unit,
    onPickTime: () -> Unit,
    onDeleteRequest: () -> Unit,
    modifier: Modifier,
) {
    val spacing = UniFlowTheme.spacing
    val fields = state.fields
    val enabled = !state.isSaving
    val isTask = state.kind == OrganizationKind.TASK
    Column(
        modifier = modifier.imePadding().verticalScroll(rememberScrollState()).padding(horizontal = spacing.md, vertical = spacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
            val titleError = stringResource(R.string.organization_title_required).takeIf { state.titleRequired }
            OutlinedTextField(
                value = fields.title,
                onValueChange = actions.onTitleChange,
                label = { Text(stringResource(if (isTask) R.string.organization_task_title else R.string.organization_exam_title)) },
                supportingText = { Text(titleError ?: stringResource(if (isTask) R.string.organization_task_title_hint else R.string.organization_exam_title_hint)) },
                isError = titleError != null,
                enabled = enabled,
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth().semantics { if (titleError != null) error(titleError) },
            )

            Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                Text(stringResource(R.string.organization_subject), style = MaterialTheme.typography.labelLarge)
                val subjectError = stringResource(R.string.schedule_subject_not_in_plan).takeIf { state.subjectNotInPlan }
                OutlinedButton(
                    onClick = onPickSubject,
                    enabled = enabled && state.subjects.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().semantics { if (subjectError != null) error(subjectError) },
                ) {
                    Text(
                        when {
                            state.selectedSubject != null -> subjectLabel(state.selectedSubject!!)
                            fields.subjectId != null -> stringResource(R.string.schedule_subject_missing)
                            else -> stringResource(R.string.organization_no_subject)
                        },
                    )
                }
                subjectError?.let { ErrorText(it) }
            }

            DateRow(
                label = stringResource(if (isTask) R.string.organization_due_date else R.string.organization_exam_date),
                date = fields.date,
                enabled = enabled,
                onPick = onPickDate,
                onClear = { actions.onDateChange(null) },
            )
            if (fields.date != null) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(
                            R.string.date_field_value,
                            stringResource(if (isTask) R.string.organization_due_time else R.string.organization_exam_time),
                            fields.minute?.let { formatMinute(it) } ?: stringResource(R.string.organization_no_time),
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f, fill = true),
                    )
                    TextButton(onClick = onPickTime, enabled = enabled) { Text(stringResource(R.string.date_field_choose)) }
                    if (fields.minute != null) {
                        TextButton(onClick = { actions.onTimeChange(null) }, enabled = enabled) { Text(stringResource(R.string.date_field_clear)) }
                    }
                }
                ReminderField(state, notificationsAllowed, enabled, actions)
            }

            if (isTask) {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                    Text(stringResource(R.string.organization_priority), style = MaterialTheme.typography.labelLarge)
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        TaskPriority.entries.forEachIndexed { index, priority ->
                            SegmentedButton(
                                selected = fields.priority == priority,
                                onClick = { actions.onPriorityChange(priority) },
                                enabled = enabled,
                                shape = SegmentedButtonDefaults.itemShape(index, TaskPriority.entries.size),
                            ) { Text(stringResource(priority.shortLabelRes)) }
                        }
                    }
                }
            } else {
                OutlinedTextField(
                    value = fields.location,
                    onValueChange = actions.onLocationChange,
                    label = { Text(stringResource(R.string.schedule_location)) },
                    enabled = enabled,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            OutlinedTextField(
                value = fields.details,
                onValueChange = actions.onDetailsChange,
                label = { Text(stringResource(if (isTask) R.string.organization_description else R.string.attempt_form_notes)) },
                enabled = enabled,
                minLines = 2,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )

            state.failure?.let {
                ErrorText(stringResource(if (it == OrganizationFormFailure.SAVE) R.string.organization_save_failed else R.string.organization_delete_failed))
            }
            PrimaryButton(
                text = stringResource(if (state.isSaving) R.string.program_form_saving else R.string.program_form_save),
                onClick = actions.onSave,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth(),
            )
            if (state.isEdit) {
                SecondaryButton(
                    text = stringResource(if (isTask) R.string.organization_task_delete else R.string.organization_exam_delete),
                    onClick = onDeleteRequest,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun ErrorText(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun subjectLabel(subject: OrganizationSubject): String =
    subject.code?.let { stringResource(R.string.schedule_subject_with_code, subject.name, it) } ?: subject.name

/** Lista de asignaturas del plan con la opción «Sin asignatura». */
@Composable
private fun SubjectDialog(subjects: List<OrganizationSubject>, selectedId: String?, onDismiss: () -> Unit, onSelect: (String?) -> Unit) {
    val spacing = UniFlowTheme.spacing
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.organization_subject)) },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                item(key = "none") { SubjectOptionRow(stringResource(R.string.organization_no_subject), selectedId == null) { onSelect(null) } }
                items(subjects, key = { it.subjectId }) { subject ->
                    SubjectOptionRow(subjectLabel(subject), subject.subjectId == selectedId) { onSelect(subject.subjectId) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) } },
    )
}

@Composable
private fun SubjectOptionRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = UniFlowTheme.spacing.minTouchTarget)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = UniFlowTheme.spacing.xs))
    }
}

/** Un recordatorio por elemento (#41): sin recordatorio o una antelación fija. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReminderField(state: OrganizationFormUiState, notificationsAllowed: Boolean, enabled: Boolean, actions: OrganizationFormActions) {
    val spacing = UniFlowTheme.spacing
    val fields = state.fields
    Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
        Text(stringResource(R.string.reminder_label), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
            FilterChip(
                selected = fields.reminder == null,
                onClick = { actions.onReminderChange(null) },
                enabled = enabled,
                label = { Text(stringResource(R.string.reminder_none)) },
            )
            ReminderOffset.entries.forEach { offset ->
                FilterChip(
                    selected = fields.reminder == offset,
                    onClick = { actions.onReminderChange(offset) },
                    enabled = enabled,
                    label = { Text(stringResource(offset.labelRes)) },
                )
            }
        }
        val at = fields.reminderAt
        if (at != null) {
            val formatter = rememberDateFormatter()
            val whenText = stringResource(R.string.organization_date_time, formatter.format(at.toLocalDate()), formatMinute(at.hour * 60 + at.minute))
            Text(
                stringResource(if (fields.minute == null) R.string.reminder_preview_default_time else R.string.reminder_preview, whenText),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val warning = when {
                state.reminderInPast -> stringResource(R.string.reminder_in_past)
                !state.remindersEnabled -> stringResource(R.string.reminder_disabled_in_settings)
                !notificationsAllowed -> stringResource(R.string.reminder_notifications_off)
                else -> null
            }
            warning?.let {
                Text(
                    "⚠ $it",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            if (!state.reminderInPast && state.remindersEnabled && !notificationsAllowed) {
                TextButton(onClick = actions.onRequestNotifications, enabled = enabled) { Text(stringResource(R.string.reminder_enable_notifications)) }
            }
        }
    }
}
