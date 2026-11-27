package com.uniflow.app.feature.periods.form

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.res.pluralStringResource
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
import com.uniflow.app.core.designsystem.component.CalendarDatePickerDialog
import com.uniflow.app.core.designsystem.component.DateRow
import com.uniflow.app.core.designsystem.component.EmptyState
import com.uniflow.app.core.designsystem.component.ErrorState
import com.uniflow.app.core.designsystem.component.LoadingState
import com.uniflow.app.core.designsystem.component.PrimaryButton
import com.uniflow.app.core.designsystem.component.SecondaryButton
import com.uniflow.app.core.designsystem.component.StateAction
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import com.uniflow.app.domain.model.AcademicPeriodStatus
import com.uniflow.app.domain.model.OfferingRule
import com.uniflow.app.domain.model.PeriodType
import com.uniflow.app.feature.curriculum.editor.labelRes
import com.uniflow.app.feature.periods.labelRes
import com.uniflow.app.feature.periods.termOfYearLabel
import java.time.LocalDate

/** Callbacks del formulario, agrupados para no repetir parámetros. */
data class PeriodFormActions(
    val onNameChange: (String) -> Unit = {},
    val onPeriodTypeChange: (PeriodType) -> Unit = {},
    val onStatusChange: (AcademicPeriodStatus) -> Unit = {},
    val onTermOfYearChange: (Int?) -> Unit = {},
    val onStartDateChange: (LocalDate?) -> Unit = {},
    val onEndDateChange: (LocalDate?) -> Unit = {},
    val onSave: () -> Unit = {},
    val onDelete: () -> Unit = {},
    val onDismissFailure: () -> Unit = {},
    val onRetryLoad: () -> Unit = {},
)

@Composable
fun AcademicPeriodFormScreen(
    onClose: () -> Unit,
    viewModel: AcademicPeriodFormViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnClose by rememberUpdatedState(onClose)
    LaunchedEffect(state.finished) {
        if (state.finished) currentOnClose()
    }
    AcademicPeriodFormContent(
        state = state,
        onClose = onClose,
        actions = PeriodFormActions(
            onNameChange = viewModel::onNameChange,
            onPeriodTypeChange = viewModel::onPeriodTypeChange,
            onStatusChange = viewModel::onStatusChange,
            onTermOfYearChange = viewModel::onTermOfYearChange,
            onStartDateChange = viewModel::onStartDateChange,
            onEndDateChange = viewModel::onEndDateChange,
            onSave = viewModel::onSave,
            onDelete = viewModel::onDelete,
            onDismissFailure = viewModel::dismissFailure,
            onRetryLoad = viewModel::retryLoad,
        ),
    )
}

private enum class DateField { START, END }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AcademicPeriodFormContent(
    state: PeriodFormUiState,
    onClose: () -> Unit,
    actions: PeriodFormActions,
    modifier: Modifier = Modifier,
) {
    var showDiscardDialog by rememberSaveable { mutableStateOf(false) }
    var showDeleteDialog by rememberSaveable { mutableStateOf(false) }
    var editingDate by rememberSaveable { mutableStateOf<DateField?>(null) }

    // Atrás (gesto, botón del sistema o flecha) nunca descarta cambios sin confirmación.
    val confirmBeforeLeaving = state.hasUnsavedChanges && !state.finished
    val requestClose = { if (confirmBeforeLeaving) showDiscardDialog = true else onClose() }
    BackHandler(enabled = confirmBeforeLeaving) { showDiscardDialog = true }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (state.isEdit) R.string.period_form_edit_title else R.string.period_form_new_title)) },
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
            PeriodFormLoad.LOADING -> LoadingState(modifier = contentModifier)
            PeriodFormLoad.ERROR -> ErrorState(
                title = stringResource(R.string.periods_error_title),
                message = stringResource(R.string.period_form_load_error_message),
                onRetry = actions.onRetryLoad,
                modifier = contentModifier,
            )
            PeriodFormLoad.NOT_FOUND -> EmptyState(
                title = stringResource(R.string.period_form_not_found_title),
                message = stringResource(R.string.period_form_not_found_message),
                action = StateAction(stringResource(R.string.action_back), onClose),
                modifier = contentModifier,
            )
            PeriodFormLoad.READY -> FormFields(
                state = state,
                actions = actions,
                onPickDate = { editingDate = it },
                onDeleteRequest = { showDeleteDialog = true },
                modifier = contentModifier,
            )
        }
    }

    editingDate?.let { field ->
        CalendarDatePickerDialog(
            initial = if (field == DateField.START) state.fields.startDate else state.fields.endDate,
            onDismiss = { editingDate = null },
            onConfirm = { date ->
                if (field == DateField.START) actions.onStartDateChange(date) else actions.onEndDateChange(date)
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
                TextButton(onClick = { showDiscardDialog = false }) { Text(stringResource(R.string.program_form_keep_editing)) }
            },
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(stringResource(R.string.period_form_delete_title)) },
            text = {
                val base = stringResource(R.string.period_form_delete_message, state.fields.name)
                val planned = if (state.plannedCount > 0) {
                    " " + pluralStringResource(R.plurals.period_form_delete_planned, state.plannedCount, state.plannedCount)
                } else {
                    ""
                }
                val blocks = if (state.scheduleBlockCount > 0) {
                    " " + pluralStringResource(R.plurals.period_form_delete_schedule, state.scheduleBlockCount, state.scheduleBlockCount)
                } else {
                    ""
                }
                Text(base + planned + blocks)
            },
            confirmButton = {
                TextButton(onClick = { showDeleteDialog = false; actions.onDelete() }) {
                    Text(stringResource(R.string.editor_delete_confirm), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { showDeleteDialog = false }) { Text(stringResource(R.string.dialog_cancel)) } },
        )
    }

    if (state.failure == PeriodFormFailure.DELETE_BLOCKED) {
        AlertDialog(
            onDismissRequest = actions.onDismissFailure,
            title = { Text(stringResource(R.string.editor_blocked_title)) },
            text = { Text(stringResource(R.string.period_form_delete_blocked)) },
            confirmButton = { TextButton(onClick = actions.onDismissFailure) { Text(stringResource(R.string.dialog_accept)) } },
        )
    }
}

@Composable
private fun FormFields(
    state: PeriodFormUiState,
    actions: PeriodFormActions,
    onPickDate: (DateField) -> Unit,
    onDeleteRequest: () -> Unit,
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
            val nameError = when {
                state.nameRequired -> stringResource(R.string.period_form_name_required)
                state.nameDuplicate -> stringResource(R.string.period_form_name_duplicate)
                else -> null
            }
            OutlinedTextField(
                value = fields.name,
                onValueChange = actions.onNameChange,
                label = { Text(stringResource(R.string.period_form_name_label)) },
                supportingText = { Text(nameError ?: stringResource(R.string.period_form_name_supporting)) },
                isError = nameError != null,
                enabled = enabled,
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth().semantics { if (nameError != null) error(nameError) },
            )

            OptionGroup(
                title = stringResource(R.string.period_form_status_label),
                options = AcademicPeriodStatus.entries.map { it to stringResource(it.labelRes) },
                selected = fields.status,
                onSelect = actions.onStatusChange,
                enabled = enabled,
            )

            OptionGroup(
                title = stringResource(R.string.editor_period_type),
                options = PeriodType.entries.map { it to stringResource(it.labelRes) },
                selected = fields.periodType,
                onSelect = actions.onPeriodTypeChange,
                enabled = enabled,
            )

            // Parte del año (#92): decide qué asignaturas del plan se ofrecen en este período.
            OfferingRule.termsPerYear(fields.periodType)?.let { terms ->
                Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                    OptionGroup(
                        title = stringResource(R.string.period_form_term_label),
                        options = listOf<Pair<Int?, String>>(null to stringResource(R.string.period_form_term_none)) +
                            (1..terms).map { it to termOfYearLabel(fields.periodType, it) },
                        selected = fields.termOfYear,
                        onSelect = actions.onTermOfYearChange,
                        enabled = enabled,
                    )
                    Text(
                        stringResource(R.string.period_form_term_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                SectionTitle(stringResource(R.string.program_form_dates_label))
                DateRow(
                    label = stringResource(R.string.period_form_start_date),
                    date = fields.startDate,
                    enabled = enabled,
                    onPick = { onPickDate(DateField.START) },
                    onClear = { actions.onStartDateChange(null) },
                )
                DateRow(
                    label = stringResource(R.string.period_form_end_date),
                    date = fields.endDate,
                    enabled = enabled,
                    onPick = { onPickDate(DateField.END) },
                    onClear = { actions.onEndDateChange(null) },
                )
                if (state.endDateBeforeStart) ErrorText(stringResource(R.string.period_form_end_before_start))
            }

            when (state.failure) {
                PeriodFormFailure.SAVE -> ErrorText(stringResource(R.string.period_form_save_failed))
                PeriodFormFailure.DELETE -> ErrorText(stringResource(R.string.period_form_delete_failed))
                PeriodFormFailure.DELETE_BLOCKED, null -> Unit
            }

            PrimaryButton(
                text = stringResource(if (state.isSaving) R.string.program_form_saving else R.string.program_form_save),
                onClick = actions.onSave,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth(),
            )
            if (state.isEdit) {
                SecondaryButton(
                    text = stringResource(R.string.period_form_delete),
                    onClick = onDeleteRequest,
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
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    enabled: Boolean,
) {
    val spacing = UniFlowTheme.spacing
    Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
        SectionTitle(title)
        Column(Modifier.selectableGroup()) {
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
    }
}

@Preview(name = "Período · claro", showBackground = true)
@Composable
private fun PeriodFormLightPreview() {
    UniFlowTheme(darkTheme = false) {
        AcademicPeriodFormContent(
            state = PeriodFormUiState(
                isEdit = true,
                load = PeriodFormLoad.READY,
                fields = PeriodFormFields("2026 – I semestre", startDate = LocalDate.of(2026, 2, 2), status = AcademicPeriodStatus.IN_PROGRESS),
            ),
            onClose = {},
            actions = PeriodFormActions(),
        )
    }
}

@Preview(name = "Período · oscuro · errores", showBackground = true)
@Composable
private fun PeriodFormDarkErrorsPreview() {
    UniFlowTheme(darkTheme = true) {
        AcademicPeriodFormContent(
            state = PeriodFormUiState(isEdit = false, load = PeriodFormLoad.READY, nameDuplicate = true, endDateBeforeStart = true),
            onClose = {},
            actions = PeriodFormActions(),
        )
    }
}
