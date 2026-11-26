package com.uniflow.app.feature.records.transfer

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.component.CalendarDatePickerDialog
import com.uniflow.app.core.designsystem.component.DateRow
import com.uniflow.app.core.designsystem.component.ErrorState
import com.uniflow.app.core.designsystem.component.LoadingState
import com.uniflow.app.core.designsystem.component.PrimaryButton
import com.uniflow.app.core.designsystem.component.SecondaryButton
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import java.time.LocalDate

data class TransferFormActions(
    val onInstitutionChange: (String) -> Unit = {},
    val onSourceSubjectChange: (String) -> Unit = {},
    val onResolutionDateChange: (LocalDate?) -> Unit = {},
    val onNotesChange: (String) -> Unit = {},
    val onSave: () -> Unit = {},
    val onDelete: () -> Unit = {},
    val onRetryLoad: () -> Unit = {},
)

@Composable
fun TransferFormScreen(onClose: () -> Unit, viewModel: TransferFormViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnClose by rememberUpdatedState(onClose)
    LaunchedEffect(state.finished) { if (state.finished) currentOnClose() }
    TransferFormContent(
        state = state,
        onClose = onClose,
        actions = TransferFormActions(
            onInstitutionChange = viewModel::onInstitutionChange,
            onSourceSubjectChange = viewModel::onSourceSubjectChange,
            onResolutionDateChange = viewModel::onResolutionDateChange,
            onNotesChange = viewModel::onNotesChange,
            onSave = viewModel::onSave,
            onDelete = viewModel::onDelete,
            onRetryLoad = viewModel::retryLoad,
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransferFormContent(state: TransferFormUiState, onClose: () -> Unit, actions: TransferFormActions, modifier: Modifier = Modifier) {
    var showDiscard by rememberSaveable { mutableStateOf(false) }
    var showDelete by rememberSaveable { mutableStateOf(false) }
    var pickingDate by rememberSaveable { mutableStateOf(false) }
    val confirmBeforeLeaving = state.hasUnsavedChanges && !state.finished
    val requestClose = { if (confirmBeforeLeaving) showDiscard = true else onClose() }
    BackHandler(enabled = confirmBeforeLeaving) { showDiscard = true }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (state.isEdit) R.string.transfer_edit_title else R.string.transfer_new_title)) },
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
            TransferFormLoad.LOADING -> LoadingState(modifier = contentModifier)
            TransferFormLoad.ERROR -> ErrorState(
                title = stringResource(R.string.plan_error_title),
                message = stringResource(R.string.transfer_load_error),
                onRetry = actions.onRetryLoad,
                modifier = contentModifier,
            )
            TransferFormLoad.READY -> Fields(state, actions, { pickingDate = true }, { showDelete = true }, contentModifier)
        }
    }

    if (pickingDate) {
        CalendarDatePickerDialog(
            initial = state.fields.resolutionDate,
            onDismiss = { pickingDate = false },
            onConfirm = { actions.onResolutionDateChange(it); pickingDate = false },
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
            title = { Text(stringResource(R.string.transfer_delete_title)) },
            text = { Text(stringResource(R.string.transfer_delete_message)) },
            confirmButton = {
                TextButton(onClick = { showDelete = false; actions.onDelete() }) {
                    Text(stringResource(R.string.editor_delete_confirm), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { showDelete = false }) { Text(stringResource(R.string.dialog_cancel)) } },
        )
    }
}

@Composable
private fun Fields(state: TransferFormUiState, actions: TransferFormActions, onPickDate: () -> Unit, onDeleteRequest: () -> Unit, modifier: Modifier) {
    val spacing = UniFlowTheme.spacing
    val fields = state.fields
    val enabled = !state.isSaving
    Column(
        modifier = modifier.imePadding().verticalScroll(rememberScrollState()).padding(horizontal = spacing.md, vertical = spacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
            Text(stringResource(R.string.transfer_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val institutionError = stringResource(R.string.transfer_institution_required).takeIf { state.institutionRequired }
            OutlinedTextField(
                value = fields.institution,
                onValueChange = actions.onInstitutionChange,
                label = { Text(stringResource(R.string.transfer_institution)) },
                supportingText = institutionError?.let { { Text(it) } },
                isError = institutionError != null,
                enabled = enabled,
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth().semantics { if (institutionError != null) error(institutionError) },
            )
            OutlinedTextField(
                value = fields.sourceSubjectName,
                onValueChange = actions.onSourceSubjectChange,
                label = { Text(stringResource(R.string.transfer_source_subject)) },
                enabled = enabled,
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            DateRow(
                label = stringResource(R.string.transfer_resolution_date),
                date = fields.resolutionDate,
                enabled = enabled,
                onPick = onPickDate,
                onClear = { actions.onResolutionDateChange(null) },
            )
            OutlinedTextField(
                value = fields.notes,
                onValueChange = actions.onNotesChange,
                label = { Text(stringResource(R.string.attempt_form_notes)) },
                enabled = enabled,
                minLines = 2,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            state.failure?.let {
                Text(
                    stringResource(
                        when (it) {
                            TransferFormFailure.SAVE -> R.string.transfer_save_failed
                            TransferFormFailure.DELETE -> R.string.transfer_delete_failed
                            TransferFormFailure.BLOCKED -> R.string.transfer_blocked
                        },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            PrimaryButton(
                text = stringResource(if (state.isSaving) R.string.program_form_saving else R.string.program_form_save),
                onClick = actions.onSave,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth(),
            )
            if (state.isEdit) {
                SecondaryButton(text = stringResource(R.string.transfer_delete), onClick = onDeleteRequest, enabled = enabled, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}
