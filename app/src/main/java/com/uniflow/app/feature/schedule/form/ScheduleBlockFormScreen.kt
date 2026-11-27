package com.uniflow.app.feature.schedule.form

import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.FilterChip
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
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.component.ErrorState
import com.uniflow.app.core.designsystem.component.LoadingState
import com.uniflow.app.core.designsystem.component.PrimaryButton
import com.uniflow.app.core.designsystem.component.SecondaryButton
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import com.uniflow.app.domain.model.ScheduleConflicts
import com.uniflow.app.domain.usecase.schedule.SubjectHint
import com.uniflow.app.domain.usecase.schedule.SubjectOption
import com.uniflow.app.feature.schedule.dayName
import com.uniflow.app.feature.schedule.dayShortName
import com.uniflow.app.feature.schedule.entryName
import com.uniflow.app.feature.schedule.formatMinute
import com.uniflow.app.feature.schedule.timeRange
import java.time.DayOfWeek

data class BlockFormActions(
    val onKindChange: (BlockKind) -> Unit = {},
    val onSubjectChange: (String) -> Unit = {},
    val onTitleChange: (String) -> Unit = {},
    val onDayChange: (DayOfWeek) -> Unit = {},
    val onStartChange: (Int) -> Unit = {},
    val onEndChange: (Int) -> Unit = {},
    val onLocationChange: (String) -> Unit = {},
    val onInstructorChange: (String) -> Unit = {},
    val onGroupChange: (String) -> Unit = {},
    val onSave: () -> Unit = {},
    val onDelete: () -> Unit = {},
    val onRetryLoad: () -> Unit = {},
)

@Composable
fun ScheduleBlockFormScreen(onClose: () -> Unit, viewModel: ScheduleBlockFormViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnClose by rememberUpdatedState(onClose)
    LaunchedEffect(state.finished) { if (state.finished) currentOnClose() }
    ScheduleBlockFormContent(
        state = state,
        onClose = onClose,
        actions = BlockFormActions(
            onKindChange = viewModel::onKindChange,
            onSubjectChange = viewModel::onSubjectChange,
            onTitleChange = viewModel::onTitleChange,
            onDayChange = viewModel::onDayChange,
            onStartChange = viewModel::onStartChange,
            onEndChange = viewModel::onEndChange,
            onLocationChange = viewModel::onLocationChange,
            onInstructorChange = viewModel::onInstructorChange,
            onGroupChange = viewModel::onGroupChange,
            onSave = viewModel::onSave,
            onDelete = viewModel::onDelete,
            onRetryLoad = viewModel::retryLoad,
        ),
    )
}

/** Qué hora se está eligiendo en el diálogo. */
private enum class TimeField { START, END }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleBlockFormContent(state: BlockFormUiState, onClose: () -> Unit, actions: BlockFormActions, modifier: Modifier = Modifier) {
    var showDiscard by rememberSaveable { mutableStateOf(false) }
    var showDelete by rememberSaveable { mutableStateOf(false) }
    var pickingSubject by rememberSaveable { mutableStateOf(false) }
    var pickingTime by rememberSaveable { mutableStateOf<TimeField?>(null) }
    val confirmBeforeLeaving = state.hasUnsavedChanges && !state.finished
    val requestClose = { if (confirmBeforeLeaving) showDiscard = true else onClose() }
    BackHandler(enabled = confirmBeforeLeaving) { showDiscard = true }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (state.isEdit) R.string.schedule_block_edit_title else R.string.schedule_block_new_title)) },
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
            BlockFormLoad.LOADING -> LoadingState(modifier = contentModifier)
            BlockFormLoad.ERROR -> ErrorState(
                title = stringResource(R.string.plan_error_title),
                message = stringResource(R.string.schedule_block_load_error),
                onRetry = actions.onRetryLoad,
                modifier = contentModifier,
            )
            BlockFormLoad.READY -> Fields(
                state = state,
                actions = actions,
                onPickSubject = { pickingSubject = true },
                onPickTime = { pickingTime = it },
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
    pickingTime?.let { field ->
        TimeDialog(
            initial = if (field == TimeField.START) state.fields.startMinute else state.fields.endMinute,
            onDismiss = { pickingTime = null },
            onConfirm = { minute ->
                if (field == TimeField.START) actions.onStartChange(minute) else actions.onEndChange(minute)
                pickingTime = null
            },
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
            title = { Text(stringResource(R.string.schedule_block_delete_title)) },
            text = { Text(stringResource(R.string.schedule_block_delete_message)) },
            confirmButton = {
                TextButton(onClick = { showDelete = false; actions.onDelete() }) {
                    Text(stringResource(R.string.editor_delete_confirm), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { showDelete = false }) { Text(stringResource(R.string.dialog_cancel)) } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Fields(
    state: BlockFormUiState,
    actions: BlockFormActions,
    onPickSubject: () -> Unit,
    onPickTime: (TimeField) -> Unit,
    onDeleteRequest: () -> Unit,
    modifier: Modifier,
) {
    val spacing = UniFlowTheme.spacing
    val fields = state.fields
    val enabled = !state.isSaving
    Column(
        modifier = modifier.imePadding().verticalScroll(rememberScrollState()).padding(horizontal = spacing.md, vertical = spacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
            Text(
                stringResource(R.string.schedule_block_period, state.periodName),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (state.subjects.isNotEmpty() || fields.kind == BlockKind.SUBJECT) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    BlockKind.entries.forEachIndexed { index, kind ->
                        SegmentedButton(
                            selected = fields.kind == kind,
                            onClick = { actions.onKindChange(kind) },
                            enabled = enabled,
                            shape = SegmentedButtonDefaults.itemShape(index, BlockKind.entries.size),
                        ) {
                            Text(stringResource(if (kind == BlockKind.SUBJECT) R.string.schedule_kind_subject else R.string.schedule_kind_activity))
                        }
                    }
                }
            } else {
                Text(stringResource(R.string.schedule_no_subjects), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            if (fields.kind == BlockKind.SUBJECT) {
                val subjectError = when {
                    state.subjectRequired -> stringResource(R.string.schedule_subject_required)
                    state.subjectNotInPlan -> stringResource(R.string.schedule_subject_not_in_plan)
                    else -> null
                }
                val selected = state.selectedSubject
                Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                    Text(stringResource(R.string.schedule_kind_subject), style = MaterialTheme.typography.labelLarge)
                    OutlinedButton(
                        onClick = onPickSubject,
                        enabled = enabled && state.subjects.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth().semantics { if (subjectError != null) error(subjectError) },
                    ) {
                        Text(
                            when {
                                selected != null -> subjectLabel(selected)
                                fields.subjectId != null -> stringResource(R.string.schedule_subject_missing)
                                else -> stringResource(R.string.schedule_choose_subject)
                            },
                        )
                    }
                    subjectError?.let { ErrorText(it) }
                }
            } else {
                val nameError = stringResource(R.string.schedule_activity_name_required).takeIf { state.nameRequired }
                OutlinedTextField(
                    value = fields.title,
                    onValueChange = actions.onTitleChange,
                    label = { Text(stringResource(R.string.schedule_activity_name)) },
                    supportingText = { Text(nameError ?: stringResource(R.string.schedule_activity_name_hint)) },
                    isError = nameError != null,
                    enabled = enabled,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth().semantics { if (nameError != null) error(nameError) },
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                Text(stringResource(R.string.schedule_day), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    DayOfWeek.entries.forEach { day ->
                        val name = dayName(day)
                        FilterChip(
                            selected = fields.day == day,
                            onClick = { actions.onDayChange(day) },
                            enabled = enabled,
                            label = { Text(dayShortName(day)) },
                            modifier = Modifier.semantics { contentDescription = name },
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                TimeButton(stringResource(R.string.schedule_start), fields.startMinute, enabled, { onPickTime(TimeField.START) }, Modifier.weight(1f))
                TimeButton(stringResource(R.string.schedule_end), fields.endMinute, enabled, { onPickTime(TimeField.END) }, Modifier.weight(1f))
            }
            if (state.invalidTime || fields.startMinute >= fields.endMinute) ErrorText(stringResource(R.string.schedule_invalid_time))

            if (state.conflicts.isNotEmpty()) {
                Text(
                    "⚠ ${stringResource(
                        R.string.schedule_form_conflict,
                        state.conflicts.map { "${entryName(it)} (${timeRange(it.block.startMinute, it.block.endMinute)})" }.joinToString(", "),
                    )}",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }

            TextInput(fields.location, actions.onLocationChange, R.string.schedule_location, enabled)
            TextInput(fields.instructor, actions.onInstructorChange, R.string.schedule_instructor, enabled, KeyboardCapitalization.Words)
            TextInput(fields.groupLabel, actions.onGroupChange, R.string.schedule_group_label, enabled, KeyboardCapitalization.Characters)

            state.failure?.let {
                ErrorText(stringResource(if (it == BlockFormFailure.SAVE) R.string.schedule_block_save_failed else R.string.schedule_block_delete_failed))
            }
            PrimaryButton(
                text = stringResource(if (state.isSaving) R.string.program_form_saving else R.string.program_form_save),
                onClick = actions.onSave,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth(),
            )
            if (state.isEdit) {
                SecondaryButton(text = stringResource(R.string.schedule_block_delete), onClick = onDeleteRequest, enabled = enabled, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun TextInput(
    value: String,
    onChange: (String) -> Unit,
    label: Int,
    enabled: Boolean,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.Sentences,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        enabled = enabled,
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = capitalization),
        modifier = Modifier.fillMaxWidth(),
    )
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
private fun TimeButton(label: String, minute: Int, enabled: Boolean, onClick: () -> Unit, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(UniFlowTheme.spacing.xxs)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        val description = stringResource(R.string.schedule_time_description, label, formatMinute(minute))
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = description },
        ) {
            Text(formatMinute(minute))
        }
    }
}

@Composable
private fun subjectLabel(option: SubjectOption): String =
    option.code?.let { stringResource(R.string.schedule_subject_with_code, option.name, it) } ?: option.name

@Composable
private fun SubjectDialog(subjects: List<SubjectOption>, selectedId: String?, onDismiss: () -> Unit, onSelect: (String) -> Unit) {
    val spacing = UniFlowTheme.spacing
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.schedule_choose_subject)) },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(subjects, key = { it.subjectId }) { option ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = spacing.minTouchTarget)
                            .selectable(selected = option.subjectId == selectedId, role = Role.RadioButton) { onSelect(option.subjectId) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = option.subjectId == selectedId, onClick = null)
                        Column(Modifier.padding(start = spacing.xs)) {
                            Text(subjectLabel(option), style = MaterialTheme.typography.bodyLarge)
                            option.hint?.let { hint ->
                                Text(
                                    stringResource(if (hint == SubjectHint.IN_PROGRESS_HERE) R.string.schedule_hint_in_progress else R.string.schedule_hint_planned),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(initial: Int, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    val context = LocalContext.current
    val clamped = initial.coerceIn(0, ScheduleConflicts.MINUTES_PER_DAY - 1)
    val pickerState = rememberTimePickerState(
        initialHour = clamped / 60,
        initialMinute = clamped % 60,
        is24Hour = DateFormat.is24HourFormat(context),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { TimePicker(state = pickerState) },
        confirmButton = { TextButton(onClick = { onConfirm(pickerState.hour * 60 + pickerState.minute) }) { Text(stringResource(R.string.dialog_accept)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) } },
    )
}
