package com.uniflow.app.feature.programs.form

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.tooling.preview.Preview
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
import com.uniflow.app.domain.model.DayShift
import com.uniflow.app.domain.model.StudyMode
import com.uniflow.app.feature.programs.formatDate
import com.uniflow.app.feature.programs.labelRes
import com.uniflow.app.feature.programs.rememberDateFormatter
import java.time.LocalDate

/** Callbacks de edición del formulario, agrupados para no repetir parámetros. */
data class ProgramFormActions(
    val onNameChange: (String) -> Unit = {},
    val onStudyModeChange: (StudyMode) -> Unit = {},
    val onDayShiftChange: (DayShift?) -> Unit = {},
    val onStartDateChange: (LocalDate?) -> Unit = {},
    val onExpectedEndDateChange: (LocalDate?) -> Unit = {},
    val onSave: () -> Unit = {},
    val onArchive: () -> Unit = {},
    val onRetryLoad: () -> Unit = {},
)

@Composable
fun ProgramFormScreen(
    onClose: () -> Unit,
    viewModel: ProgramFormViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnClose by rememberUpdatedState(onClose)
    LaunchedEffect(state.outcome) {
        if (state.outcome != null) currentOnClose()
    }
    ProgramFormContent(
        state = state,
        onClose = onClose,
        actions = ProgramFormActions(
            onNameChange = viewModel::onNameChange,
            onStudyModeChange = viewModel::onStudyModeChange,
            onDayShiftChange = viewModel::onDayShiftChange,
            onStartDateChange = viewModel::onStartDateChange,
            onExpectedEndDateChange = viewModel::onExpectedEndDateChange,
            onSave = viewModel::onSave,
            onArchive = viewModel::onArchive,
            onRetryLoad = viewModel::retryLoad,
        ),
    )
}

private enum class DateField { START, END }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProgramFormContent(
    state: ProgramFormUiState,
    onClose: () -> Unit,
    actions: ProgramFormActions,
    modifier: Modifier = Modifier,
) {
    var showDiscardDialog by rememberSaveable { mutableStateOf(false) }
    var showArchiveDialog by rememberSaveable { mutableStateOf(false) }
    var editingDate by rememberSaveable { mutableStateOf<DateField?>(null) }

    // Atrás (gesto, botón del sistema o flecha) nunca descarta cambios sin confirmación.
    val confirmBeforeLeaving = state.hasUnsavedChanges && state.outcome == null
    val requestClose = { if (confirmBeforeLeaving) showDiscardDialog = true else onClose() }
    BackHandler(enabled = confirmBeforeLeaving) { showDiscardDialog = true }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(if (state.isEdit) R.string.program_form_edit_title else R.string.program_form_new_title))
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
            ProgramFormLoad.LOADING -> LoadingState(modifier = contentModifier)
            ProgramFormLoad.ERROR -> ErrorState(
                title = stringResource(R.string.program_form_load_error_title),
                message = stringResource(R.string.program_form_load_error_message),
                onRetry = actions.onRetryLoad,
                modifier = contentModifier,
            )
            ProgramFormLoad.NOT_FOUND -> EmptyState(
                title = stringResource(R.string.program_form_not_found_title),
                message = stringResource(R.string.program_form_not_found_message),
                action = StateAction(stringResource(R.string.action_back), onClose),
                modifier = contentModifier,
            )
            ProgramFormLoad.READY -> ProgramFormFieldsSection(
                state = state,
                actions = actions,
                onPickDate = { editingDate = it },
                onArchiveRequest = { showArchiveDialog = true },
                modifier = contentModifier,
            )
        }
    }

    editingDate?.let { field ->
        val current = if (field == DateField.START) state.fields.startDate else state.fields.expectedEndDate
        ProgramDatePickerDialog(
            initial = current,
            onDismiss = { editingDate = null },
            onConfirm = { date ->
                if (field == DateField.START) actions.onStartDateChange(date) else actions.onExpectedEndDateChange(date)
                editingDate = null
            },
        )
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text(stringResource(R.string.program_form_discard_dialog_title)) },
            text = { Text(stringResource(R.string.program_form_discard_dialog_message)) },
            confirmButton = {
                TextButton(onClick = { showDiscardDialog = false; onClose() }) {
                    Text(stringResource(R.string.program_form_discard_confirm), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) {
                    Text(stringResource(R.string.program_form_keep_editing))
                }
            },
        )
    }

    if (showArchiveDialog) {
        AlertDialog(
            onDismissRequest = { showArchiveDialog = false },
            title = { Text(stringResource(R.string.program_form_archive_dialog_title)) },
            text = {
                Text(
                    stringResource(
                        if (state.hasUnsavedChanges) R.string.program_form_archive_dialog_message_unsaved
                        else R.string.program_form_archive_dialog_message,
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = { showArchiveDialog = false; actions.onArchive() }) {
                    Text(stringResource(R.string.program_form_archive_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showArchiveDialog = false }) { Text(stringResource(R.string.dialog_cancel)) }
            },
        )
    }
}

@Composable
private fun ProgramFormFieldsSection(
    state: ProgramFormUiState,
    actions: ProgramFormActions,
    onPickDate: (DateField) -> Unit,
    onArchiveRequest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = UniFlowTheme.spacing
    val fields = state.fields
    val enabled = !state.isSaving
    Column(
        modifier = modifier
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = spacing.md, vertical = spacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing.lg),
        ) {
            if (state.isArchived) {
                Text(
                    text = stringResource(R.string.program_form_archived_notice),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            val nameError = stringResource(R.string.program_form_name_required).takeIf { state.nameRequired }
            OutlinedTextField(
                value = fields.name,
                onValueChange = actions.onNameChange,
                label = { Text(stringResource(R.string.program_form_name_label)) },
                supportingText = { Text(nameError ?: stringResource(R.string.program_form_name_supporting)) },
                isError = nameError != null,
                enabled = enabled,
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth().semantics { if (nameError != null) error(nameError) },
            )

            OptionGroup(
                title = stringResource(R.string.program_form_mode_label),
                error = stringResource(R.string.program_form_mode_required).takeIf { state.studyModeRequired },
                options = StudyMode.entries.map<StudyMode, Pair<StudyMode?, String>> { it to stringResource(it.labelRes) },
                selected = fields.studyMode,
                onSelect = { mode -> mode?.let(actions.onStudyModeChange) },
                enabled = enabled,
            )

            if (fields.studyMode == StudyMode.DAY) {
                OptionGroup(
                    title = stringResource(R.string.program_form_shift_label),
                    error = null,
                    options = listOf<Pair<DayShift?, String>>(null to stringResource(R.string.day_shift_unspecified)) +
                        DayShift.entries.map { it to stringResource(it.labelRes) },
                    selected = fields.dayShift,
                    onSelect = actions.onDayShiftChange,
                    enabled = enabled,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                SectionTitle(stringResource(R.string.program_form_dates_label))
                DateRow(
                    label = stringResource(R.string.program_form_start_date),
                    date = fields.startDate,
                    enabled = enabled,
                    onPick = { onPickDate(DateField.START) },
                    onClear = { actions.onStartDateChange(null) },
                )
                DateRow(
                    label = stringResource(R.string.program_form_expected_end_date),
                    date = fields.expectedEndDate,
                    enabled = enabled,
                    onPick = { onPickDate(DateField.END) },
                    onClear = { actions.onExpectedEndDateChange(null) },
                )
                if (state.endDateBeforeStart) {
                    ErrorText(stringResource(R.string.program_form_end_before_start))
                }
            }

            state.failure?.let {
                ErrorText(
                    stringResource(
                        when (it) {
                            ProgramFormFailure.SAVE -> R.string.program_form_save_failed
                            ProgramFormFailure.ARCHIVE -> R.string.program_form_archive_failed
                        },
                    ),
                )
            }

            PrimaryButton(
                text = stringResource(if (state.isSaving) R.string.program_form_saving else R.string.program_form_save),
                onClick = actions.onSave,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth(),
            )
            if (state.isEdit && !state.isArchived) {
                SecondaryButton(
                    text = stringResource(R.string.program_form_archive),
                    onClick = onArchiveRequest,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text = text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
}

@Composable
private fun ErrorText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** Grupo de opciones excluyentes accesible: cada fila completa es el objetivo táctil. */
@Composable
private fun <T> OptionGroup(
    title: String,
    error: String?,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    enabled: Boolean,
) {
    val spacing = UniFlowTheme.spacing
    Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
        SectionTitle(title)
        Column(Modifier.selectableGroup().semantics { if (error != null) error(error) }) {
            options.forEach { (value, label) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = spacing.minTouchTarget)
                        .selectable(selected = value == selected, enabled = enabled, role = Role.RadioButton, onClick = { onSelect(value) }),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                ) {
                    RadioButton(selected = value == selected, onClick = null, enabled = enabled)
                    Text(text = label, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        if (error != null) ErrorText(error)
    }
}

@Composable
private fun DateRow(
    label: String,
    date: LocalDate?,
    enabled: Boolean,
    onPick: () -> Unit,
    onClear: () -> Unit,
) {
    val formatter = rememberDateFormatter()
    val value = date?.let { formatter.formatDate(it) } ?: stringResource(R.string.program_form_date_unset)
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.Center,
        horizontalArrangement = Arrangement.spacedBy(UniFlowTheme.spacing.xs),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.program_form_date_value, label, value),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f, fill = true),
        )
        TextButton(onClick = onPick, enabled = enabled) { Text(stringResource(R.string.program_form_date_choose)) }
        if (date != null) {
            TextButton(onClick = onClear, enabled = enabled) { Text(stringResource(R.string.program_form_date_clear)) }
        }
    }
}

private const val MILLIS_PER_DAY = 86_400_000L

/** El selector trabaja en milisegundos UTC a medianoche; se convierte a fecha de calendario. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProgramDatePickerDialog(
    initial: LocalDate?,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate) -> Unit,
) {
    val pickerState = rememberDatePickerState(initialSelectedDateMillis = initial?.toEpochDay()?.times(MILLIS_PER_DAY))
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = { pickerState.selectedDateMillis?.let { onConfirm(LocalDate.ofEpochDay(Math.floorDiv(it, MILLIS_PER_DAY))) } },
                enabled = pickerState.selectedDateMillis != null,
            ) { Text(stringResource(R.string.dialog_accept)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) } },
    ) {
        DatePicker(state = pickerState)
    }
}

@Preview(name = "Formulario · claro", showBackground = true)
@Composable
private fun ProgramFormLightPreview() {
    UniFlowTheme(darkTheme = false) {
        ProgramFormContent(
            state = ProgramFormUiState(
                isEdit = true,
                load = ProgramFormLoad.READY,
                fields = ProgramFormFields("Ingeniería en Sistemas", StudyMode.DAY, DayShift.MORNING, LocalDate.of(2024, 3, 1)),
            ),
            onClose = {},
            actions = ProgramFormActions(),
        )
    }
}

@Preview(name = "Formulario · oscuro · errores", showBackground = true)
@Composable
private fun ProgramFormDarkErrorsPreview() {
    UniFlowTheme(darkTheme = true) {
        ProgramFormContent(
            state = ProgramFormUiState(
                isEdit = false,
                load = ProgramFormLoad.READY,
                nameRequired = true,
                studyModeRequired = true,
                failure = ProgramFormFailure.SAVE,
            ),
            onClose = {},
            actions = ProgramFormActions(),
        )
    }
}
