package com.uniflow.app.feature.records.form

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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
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
import com.uniflow.app.domain.model.AttemptStatus
import com.uniflow.app.domain.model.RequirementKind
import com.uniflow.app.feature.records.AttemptStatusLabel

/** Callbacks del formulario, agrupados para no repetir parámetros. */
data class AttemptFormActions(
    val onStatusChange: (AttemptStatus) -> Unit = {},
    val onPeriodChange: (String?) -> Unit = {},
    val onNotesChange: (String) -> Unit = {},
    val onElectiveChoiceChange: (String?) -> Unit = {},
    val onSave: () -> Unit = {},
    val onDelete: () -> Unit = {},
    val onDismissFailure: () -> Unit = {},
    val onRetryLoad: () -> Unit = {},
)

@Composable
fun AttemptFormScreen(
    onClose: () -> Unit,
    viewModel: AttemptFormViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnClose by rememberUpdatedState(onClose)
    LaunchedEffect(state.finished) {
        if (state.finished) currentOnClose()
    }
    AttemptFormContent(
        state = state,
        onClose = onClose,
        actions = AttemptFormActions(
            onStatusChange = viewModel::onStatusChange,
            onPeriodChange = viewModel::onPeriodChange,
            onNotesChange = viewModel::onNotesChange,
            onElectiveChoiceChange = viewModel::onElectiveChoiceChange,
            onSave = viewModel::onSave,
            onDelete = viewModel::onDelete,
            onDismissFailure = viewModel::dismissFailure,
            onRetryLoad = viewModel::retryLoad,
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttemptFormContent(
    state: AttemptFormUiState,
    onClose: () -> Unit,
    actions: AttemptFormActions,
    modifier: Modifier = Modifier,
) {
    var showDiscardDialog by rememberSaveable { mutableStateOf(false) }
    var showDeleteDialog by rememberSaveable { mutableStateOf(false) }

    // Atrás nunca descarta cambios sin confirmación.
    val confirmBeforeLeaving = state.hasUnsavedChanges && !state.finished
    val requestClose = { if (confirmBeforeLeaving) showDiscardDialog = true else onClose() }
    BackHandler(enabled = confirmBeforeLeaving) { showDiscardDialog = true }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (state.isEdit) R.string.attempt_form_edit_title else R.string.attempt_form_new_title)) },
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
            AttemptFormLoad.LOADING -> LoadingState(modifier = contentModifier)
            AttemptFormLoad.ERROR -> ErrorState(
                title = stringResource(R.string.plan_error_title),
                message = stringResource(R.string.attempt_form_load_error),
                onRetry = actions.onRetryLoad,
                modifier = contentModifier,
            )
            AttemptFormLoad.NOT_FOUND -> EmptyState(
                title = stringResource(R.string.attempt_form_not_found_title),
                message = stringResource(R.string.attempt_form_not_found_message),
                action = StateAction(stringResource(R.string.action_back), onClose),
                modifier = contentModifier,
            )
            AttemptFormLoad.BLOCKED -> EmptyState(
                title = stringResource(R.string.attempt_form_blocked_title),
                message = stringResource(R.string.attempt_form_blocked_message),
                action = StateAction(stringResource(R.string.action_back), onClose),
                modifier = contentModifier,
            )
            AttemptFormLoad.READY -> FormFields(state, actions, onDeleteRequest = { showDeleteDialog = true }, modifier = contentModifier)
        }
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
            title = { Text(stringResource(R.string.attempt_form_delete_title)) },
            text = { Text(stringResource(R.string.attempt_form_delete_message, state.attemptNumber)) },
            confirmButton = {
                TextButton(onClick = { showDeleteDialog = false; actions.onDelete() }) {
                    Text(stringResource(R.string.editor_delete_confirm), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { showDeleteDialog = false }) { Text(stringResource(R.string.dialog_cancel)) } },
        )
    }
}

@Composable
private fun FormFields(state: AttemptFormUiState, actions: AttemptFormActions, onDeleteRequest: () -> Unit, modifier: Modifier) {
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
            Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                Text(state.subjectName, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                Text(
                    stringResource(R.string.subject_history_attempt, state.attemptNumber),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                SectionTitle(stringResource(R.string.attempt_form_result))
                if (state.statusOptions.size < AttemptStatus.entries.size) {
                    Hint(stringResource(R.string.attempt_form_result_previous_hint))
                }
                Column(Modifier.selectableGroup()) {
                    state.statusOptions.forEach { status ->
                        OptionRow(selected = fields.status == status, enabled = enabled, onClick = { actions.onStatusChange(status) }) {
                            AttemptStatusLabel(status, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
                if (state.statusError) ErrorText(stringResource(R.string.attempt_form_result_only_last))
            }

            if (state.electiveOptions.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                    SectionTitle(stringResource(R.string.attempt_form_elective))
                    Hint(stringResource(R.string.attempt_form_elective_hint))
                    Column(Modifier.selectableGroup()) {
                        OptionRow(selected = fields.electiveChoice == null, enabled = enabled, onClick = { actions.onElectiveChoiceChange(null) }) {
                            Text(stringResource(R.string.attempt_form_elective_none), style = MaterialTheme.typography.bodyLarge)
                        }
                        state.electiveOptions.forEach { option ->
                            OptionRow(selected = fields.electiveChoice == option, enabled = enabled, onClick = { actions.onElectiveChoiceChange(option) }) {
                                Text(option, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                    // Aviso, no bloqueo: la universidad pudo hacer una excepción (#156).
                    state.electiveChecks[fields.electiveChoice]?.takeIf { !it.satisfied }?.let { check ->
                        Column(
                            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            verticalArrangement = Arrangement.spacedBy(spacing.xxs),
                        ) {
                            Text(stringResource(R.string.attempt_form_elective_unmet), style = MaterialTheme.typography.bodySmall)
                            check.missing.forEach { condition ->
                                Text(
                                    "• " + stringResource(
                                        when (condition.kind) {
                                            RequirementKind.PASSED -> R.string.subject_condition_passed
                                            RequirementKind.TAKEN -> R.string.subject_condition_taken
                                            RequirementKind.CONCURRENT -> R.string.subject_condition_concurrent
                                        },
                                        condition.requiredName,
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                SectionTitle(stringResource(R.string.attempt_form_period))
                Hint(stringResource(R.string.attempt_form_period_hint))
                Column(Modifier.selectableGroup()) {
                    OptionRow(selected = fields.periodId == null, enabled = enabled, onClick = { actions.onPeriodChange(null) }) {
                        Text(stringResource(R.string.attempt_form_no_period), style = MaterialTheme.typography.bodyLarge)
                    }
                    state.periodOptions.forEach { period ->
                        OptionRow(selected = fields.periodId == period.id, enabled = enabled, onClick = { actions.onPeriodChange(period.id) }) {
                            Column {
                                Text(period.name, style = MaterialTheme.typography.bodyLarge)
                                if (period.notOffered) Hint(stringResource(R.string.attempt_form_period_not_offered_short))
                            }
                        }
                    }
                }
                // Aviso, no bloqueo: la universidad pudo hacer una excepción (#92).
                if (state.periodOptions.any { it.id == fields.periodId && it.notOffered }) {
                    Text(
                        stringResource(R.string.attempt_form_period_not_offered),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
                if (state.periodOptions.isEmpty()) Hint(stringResource(R.string.attempt_form_no_periods_yet))
                if (state.periodError) ErrorText(stringResource(R.string.attempt_form_period_invalid))
            }

            OutlinedTextField(
                value = fields.notes,
                onValueChange = actions.onNotesChange,
                label = { Text(stringResource(R.string.attempt_form_notes)) },
                supportingText = { Text(stringResource(R.string.attempt_form_notes_hint)) },
                enabled = enabled,
                minLines = 2,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )

            state.failure?.let {
                ErrorText(
                    stringResource(
                        when (it) {
                            AttemptFormFailure.SAVE -> R.string.attempt_form_save_failed
                            AttemptFormFailure.DELETE -> R.string.attempt_form_delete_failed
                            AttemptFormFailure.BLOCKED -> R.string.attempt_form_blocked_message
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
            if (state.canDelete) {
                SecondaryButton(
                    text = stringResource(R.string.attempt_form_delete),
                    onClick = onDeleteRequest,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** Fila de opción excluyente: la fila completa es el objetivo táctil. */
@Composable
private fun OptionRow(selected: Boolean, enabled: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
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
private fun SectionTitle(text: String) {
    Text(text = text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

@Preview(name = "Intento · claro", showBackground = true)
@Composable
private fun AttemptFormLightPreview() {
    UniFlowTheme(darkTheme = false) {
        AttemptFormContent(
            state = AttemptFormUiState(
                isEdit = false,
                load = AttemptFormLoad.READY,
                subjectName = "Programación I",
                attemptNumber = 2,
                periodOptions = listOf(PeriodOptionUi("p", "2026 – I semestre")),
                fields = AttemptFormFields(AttemptStatus.IN_PROGRESS, "p"),
            ),
            onClose = {},
            actions = AttemptFormActions(),
        )
    }
}

@Preview(name = "Intento · oscuro · anterior", showBackground = true)
@Composable
private fun AttemptFormDarkPreview() {
    UniFlowTheme(darkTheme = true) {
        AttemptFormContent(
            state = AttemptFormUiState(
                isEdit = true,
                load = AttemptFormLoad.READY,
                subjectName = "Programación I",
                statusOptions = listOf(AttemptStatus.FAILED, AttemptStatus.WITHDRAWN),
                fields = AttemptFormFields(AttemptStatus.FAILED),
                periodError = true,
            ),
            onClose = {},
            actions = AttemptFormActions(),
        )
    }
}
