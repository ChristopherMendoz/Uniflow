package com.uniflow.app.feature.curriculum.subjectform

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
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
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
import com.uniflow.app.domain.usecase.curriculum.CurriculumValidationError

data class SubjectFormActions(
    val onNameChange: (String) -> Unit = {},
    val onCodeChange: (String) -> Unit = {},
    val onCreditsChange: (String) -> Unit = {},
    val onDescriptionChange: (String) -> Unit = {},
    val onNotesChange: (String) -> Unit = {},
    val onPeriodChange: (String?) -> Unit = {},
    val onSave: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onEditRequirements: () -> Unit = {},
)

@Composable
fun SubjectFormScreen(
    onClose: () -> Unit,
    onEditRequirements: (String) -> Unit,
    viewModel: SubjectFormViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnClose by rememberUpdatedState(onClose)
    LaunchedEffect(state.saved) { if (state.saved) currentOnClose() }
    SubjectFormContent(
        state = state,
        onClose = onClose,
        actions = SubjectFormActions(
            onNameChange = viewModel::onNameChange,
            onCodeChange = viewModel::onCodeChange,
            onCreditsChange = viewModel::onCreditsChange,
            onDescriptionChange = viewModel::onDescriptionChange,
            onNotesChange = viewModel::onNotesChange,
            onPeriodChange = viewModel::onPeriodChange,
            onSave = viewModel::onSave,
            onRetry = viewModel::retry,
            onEditRequirements = { viewModel.curriculumSubjectId?.let(onEditRequirements) },
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubjectFormContent(state: SubjectFormUiState, onClose: () -> Unit, actions: SubjectFormActions, modifier: Modifier = Modifier) {
    var showDiscard by rememberSaveable { mutableStateOf(false) }
    val confirmBeforeLeaving = state.hasUnsavedChanges && !state.saved
    val requestClose = { if (confirmBeforeLeaving) showDiscard = true else onClose() }
    BackHandler(enabled = confirmBeforeLeaving) { showDiscard = true }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (state.isEdit) R.string.subject_form_edit_title else R.string.subject_form_new_title)) },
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
            SubjectFormLoad.LOADING -> LoadingState(modifier = contentModifier)
            SubjectFormLoad.ERROR -> ErrorState(
                title = stringResource(R.string.plan_error_title),
                message = stringResource(R.string.plan_error_message),
                onRetry = actions.onRetry,
                modifier = contentModifier,
            )
            SubjectFormLoad.NOT_FOUND -> EmptyState(
                title = stringResource(R.string.subject_not_found_title),
                message = stringResource(R.string.subject_not_found_message),
                action = StateAction(stringResource(R.string.action_back), onClose),
                modifier = contentModifier,
            )
            SubjectFormLoad.READY -> Fields(state, actions, contentModifier)
        }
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
}

@Composable
private fun Fields(state: SubjectFormUiState, actions: SubjectFormActions, modifier: Modifier) {
    val spacing = UniFlowTheme.spacing
    val fields = state.fields
    val enabled = !state.isSaving
    val errors = state.errors
    Column(
        modifier = modifier.imePadding().verticalScroll(rememberScrollState()).padding(spacing.md),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
            val nameError = when {
                CurriculumValidationError.SUBJECT_NAME_REQUIRED in errors -> stringResource(R.string.subject_form_name_required)
                CurriculumValidationError.SUBJECT_DUPLICATE_IN_PERIOD in errors -> stringResource(R.string.subject_form_duplicate_in_period)
                else -> null
            }
            FormField(fields.name, actions.onNameChange, R.string.subject_form_name, nameError, null, enabled, KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
            FormField(
                fields.code, actions.onCodeChange, R.string.subject_form_code,
                stringResource(R.string.subject_form_code_duplicate).takeIf { CurriculumValidationError.SUBJECT_CODE_DUPLICATE in errors },
                stringResource(R.string.subject_form_unknown_hint), enabled, KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
            )
            FormField(
                fields.credits, actions.onCreditsChange, R.string.subject_form_credits,
                stringResource(R.string.subject_form_credits_invalid).takeIf { CurriculumValidationError.CREDITS_INVALID in errors },
                stringResource(R.string.subject_form_unknown_hint), enabled, KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            FormField(fields.description, actions.onDescriptionChange, R.string.subject_form_description, null, null, enabled, KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), singleLine = false)
            FormField(fields.notes, actions.onNotesChange, R.string.subject_form_notes, null, null, enabled, KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), singleLine = false)

            Text(stringResource(R.string.subject_form_period), style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
            Column(Modifier.selectableGroup()) {
                state.periods.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = spacing.minTouchTarget)
                            .selectable(selected = fields.periodId == option.id, enabled = enabled, role = Role.RadioButton, onClick = { actions.onPeriodChange(option.id) }),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    ) {
                        RadioButton(selected = fields.periodId == option.id, onClick = null, enabled = enabled)
                        Text(option.name ?: stringResource(R.string.plan_unplaced_section))
                    }
                }
            }
            if (state.saveFailed) {
                Text(
                    text = stringResource(R.string.subject_form_save_failed),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            PrimaryButton(
                text = stringResource(if (state.isSaving) R.string.program_form_saving else R.string.program_form_save),
                onClick = actions.onSave,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth(),
            )
            // Los requisitos se guardan aparte: solo para asignaturas ya creadas.
            if (state.isEdit) {
                SecondaryButton(
                    text = stringResource(R.string.subject_form_edit_requirements),
                    onClick = actions.onEditRequirements,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun FormField(
    value: String,
    onValueChange: (String) -> Unit,
    label: Int,
    error: String?,
    hint: String?,
    enabled: Boolean,
    keyboardOptions: KeyboardOptions,
    singleLine: Boolean = true,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(label)) },
        supportingText = (error ?: hint)?.let { text -> { Text(text) } },
        isError = error != null,
        enabled = enabled,
        singleLine = singleLine,
        keyboardOptions = keyboardOptions,
        modifier = Modifier.fillMaxWidth().semantics { if (error != null) error(error) },
    )
}
