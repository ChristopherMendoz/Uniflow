package com.uniflow.app.feature.curriculum.requirements

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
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
import com.uniflow.app.domain.model.RequirementKind
import com.uniflow.app.domain.usecase.curriculum.RequirementError
import com.uniflow.app.domain.usecase.curriculum.SubjectRequirements

data class RequirementsActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onAddAlternative: () -> Unit = {},
    val onEditAlternative: (String) -> Unit = {},
    val onToggle: (String, RequirementKind) -> Unit = { _, _ -> },
    val onSaveAlternative: () -> Unit = {},
    val onDismissEditor: () -> Unit = {},
    val onRequestDelete: (Int, String) -> Unit = { _, _ -> },
    val onConfirmDelete: () -> Unit = {},
    val onDismissDelete: () -> Unit = {},
    val onOpenEquivalencePicker: () -> Unit = {},
    val onPickEquivalence: (String) -> Unit = {},
    val onDismissEquivalencePicker: () -> Unit = {},
    val onRemoveEquivalence: (String) -> Unit = {},
    val onDismissMessage: () -> Unit = {},
)

@Composable
fun SubjectRequirementsScreen(onBack: () -> Unit, viewModel: SubjectRequirementsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val dialogs by viewModel.dialogs.collectAsStateWithLifecycle()
    SubjectRequirementsContent(
        state = state,
        dialogs = dialogs,
        actions = RequirementsActions(
            onBack = onBack,
            onRetry = viewModel::retry,
            onAddAlternative = viewModel::openNewAlternative,
            onEditAlternative = viewModel::openAlternative,
            onToggle = viewModel::toggle,
            onSaveAlternative = viewModel::saveAlternative,
            onDismissEditor = viewModel::dismissEditor,
            onRequestDelete = viewModel::requestDeleteAlternative,
            onConfirmDelete = viewModel::confirmDelete,
            onDismissDelete = viewModel::dismissDelete,
            onOpenEquivalencePicker = viewModel::openEquivalencePicker,
            onPickEquivalence = viewModel::addEquivalenceWith,
            onDismissEquivalencePicker = viewModel::dismissEquivalencePicker,
            onRemoveEquivalence = viewModel::removeEquivalenceById,
            onDismissMessage = viewModel::dismissMessage,
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubjectRequirementsContent(
    state: RequirementsUiState,
    dialogs: RequirementsDialogs,
    actions: RequirementsActions,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.requirements_title)) },
                navigationIcon = {
                    IconButton(onClick = actions.onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { innerPadding ->
        val contentModifier = Modifier.fillMaxSize().padding(innerPadding)
        when (state) {
            RequirementsUiState.Loading -> LoadingState(modifier = contentModifier)
            RequirementsUiState.Error -> ErrorState(
                title = stringResource(R.string.plan_error_title),
                message = stringResource(R.string.plan_error_message),
                onRetry = actions.onRetry,
                modifier = contentModifier,
            )
            RequirementsUiState.NotFound -> EmptyState(
                title = stringResource(R.string.subject_not_found_title),
                message = stringResource(R.string.subject_not_found_message),
                action = StateAction(stringResource(R.string.action_back), actions.onBack),
                modifier = contentModifier,
            )
            is RequirementsUiState.Content -> {
                RequirementsBody(state.data, dialogs.isBusy, actions, contentModifier)
                dialogs.editor?.let { AlternativeEditorDialog(state.data, it, actions) }
                if (dialogs.equivalencePickerOpen) EquivalencePickerDialog(state.data, actions)
            }
        }
    }

    dialogs.pendingDelete?.let { (index, _) ->
        AlertDialog(
            onDismissRequest = actions.onDismissDelete,
            title = { Text(stringResource(R.string.requirements_delete_title, index)) },
            text = { Text(stringResource(R.string.requirements_delete_message)) },
            confirmButton = {
                TextButton(onClick = actions.onConfirmDelete) {
                    Text(stringResource(R.string.editor_delete_confirm), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = actions.onDismissDelete) { Text(stringResource(R.string.dialog_cancel)) } },
        )
    }
    dialogs.message?.let { message ->
        AlertDialog(
            onDismissRequest = actions.onDismissMessage,
            text = {
                Text(
                    when (message) {
                        RequirementsMessage.Failed -> stringResource(R.string.editor_action_failed)
                        is RequirementsMessage.Warnings -> stringResource(R.string.requirements_warning_order, message.names.joinToString(", "))
                    },
                )
            },
            confirmButton = { TextButton(onClick = actions.onDismissMessage) { Text(stringResource(R.string.dialog_accept)) } },
        )
    }
}

@Composable
private fun RequirementsBody(data: SubjectRequirements, busy: Boolean, actions: RequirementsActions, modifier: Modifier) {
    val spacing = UniFlowTheme.spacing
    val editable = data.isEditable && !busy
    Column(modifier.verticalScroll(rememberScrollState()).padding(spacing.md), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
            Text(
                stringResource(R.string.requirements_subject, data.target.subject.name),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            if (!data.isEditable) {
                Text(stringResource(R.string.requirements_not_editable), style = MaterialTheme.typography.bodyMedium)
            }
            if (data.groups.isEmpty()) {
                Text(stringResource(R.string.requirements_none), style = MaterialTheme.typography.bodyMedium)
            } else {
                Text(
                    stringResource(R.string.requirements_explanation),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            data.groups.forEachIndexed { index, group ->
                val number = index + 1
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(spacing.sm)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                stringResource(R.string.requirements_option, number),
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f).padding(start = spacing.xs).semantics { heading() },
                            )
                            if (data.isEditable) {
                                IconButton(onClick = { actions.onEditAlternative(group.id) }, enabled = editable) {
                                    Icon(painterResource(R.drawable.ic_edit), stringResource(R.string.requirements_edit_option, number))
                                }
                                IconButton(onClick = { actions.onRequestDelete(number, group.id) }, enabled = editable) {
                                    Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.requirements_delete_option, number))
                                }
                            }
                        }
                        group.conditions.forEach { condition ->
                            val name = data.nameOf(condition.requiredCurriculumSubjectId).orEmpty()
                            Text(
                                text = stringResource(
                                    when (condition.kind) {
                                        RequirementKind.PASSED -> R.string.subject_condition_passed
                                        RequirementKind.TAKEN -> R.string.subject_condition_taken
                                        RequirementKind.CONCURRENT -> R.string.subject_condition_concurrent
                                    },
                                    name,
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(horizontal = spacing.xs, vertical = spacing.xxs),
                            )
                        }
                    }
                }
            }
            if (data.isEditable) {
                PrimaryButton(stringResource(R.string.requirements_add_option), actions.onAddAlternative, Modifier.fillMaxWidth(), enabled = editable)
            }

            Text(
                stringResource(R.string.requirements_equivalences_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = spacing.md).semantics { heading() },
            )
            Text(stringResource(R.string.requirements_equivalences_explanation), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (data.equivalences.isEmpty()) {
                Text(stringResource(R.string.requirements_equivalences_none), style = MaterialTheme.typography.bodyMedium)
            }
            data.equivalences.forEach { equivalence ->
                val name = data.nameOf(equivalence.equivalentCurriculumSubjectId) ?: stringResource(R.string.requirements_other_version)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = spacing.minTouchTarget)) {
                    Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    if (data.isEditable) {
                        IconButton(onClick = { actions.onRemoveEquivalence(equivalence.id) }, enabled = editable) {
                            Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.requirements_remove_equivalence, name))
                        }
                    }
                }
            }
            if (data.isEditable) {
                SecondaryButton(stringResource(R.string.requirements_add_equivalence), actions.onOpenEquivalencePicker, Modifier.fillMaxWidth(), enabled = editable)
            }
        }
    }
}

@Composable
private fun AlternativeEditorDialog(data: SubjectRequirements, editor: AlternativeEditorState, actions: RequirementsActions) {
    val spacing = UniFlowTheme.spacing
    AlertDialog(
        onDismissRequest = actions.onDismissEditor,
        title = { Text(stringResource(if (editor.groupId == null) R.string.requirements_editor_new else R.string.requirements_editor_edit)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                Text(stringResource(R.string.requirements_editor_hint), style = MaterialTheme.typography.bodySmall)
                editor.errors.firstOrNull()?.let { error ->
                    Text(
                        text = errorText(error),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                    )
                }
                if (data.candidates.isEmpty()) {
                    Text(stringResource(R.string.requirements_no_candidates), style = MaterialTheme.typography.bodyMedium)
                }
                data.candidates.forEach { candidate ->
                    val id = candidate.placement.id
                    val selected = editor.selections[id]
                    Column {
                        Text(candidate.subject.name, style = MaterialTheme.typography.bodyLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                            // La descripción incluye la asignatura: TalkBack no lee solo "Aprobada" o "Cursada".
                            val passedFor = stringResource(R.string.requirements_kind_passed_for, candidate.subject.name)
                            val takenFor = stringResource(R.string.requirements_kind_taken_for, candidate.subject.name)
                            val concurrentFor = stringResource(R.string.requirements_kind_concurrent_for, candidate.subject.name)
                            FilterChip(
                                selected = selected == RequirementKind.PASSED,
                                onClick = { actions.onToggle(id, RequirementKind.PASSED) },
                                label = { Text(stringResource(R.string.requirements_kind_passed)) },
                                modifier = Modifier.semantics { contentDescription = passedFor },
                            )
                            FilterChip(
                                selected = selected == RequirementKind.TAKEN,
                                onClick = { actions.onToggle(id, RequirementKind.TAKEN) },
                                label = { Text(stringResource(R.string.requirements_kind_taken)) },
                                modifier = Modifier.semantics { contentDescription = takenFor },
                            )
                            FilterChip(
                                selected = selected == RequirementKind.CONCURRENT,
                                onClick = { actions.onToggle(id, RequirementKind.CONCURRENT) },
                                label = { Text(stringResource(R.string.requirements_kind_concurrent)) },
                                modifier = Modifier.semantics { contentDescription = concurrentFor },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = actions.onSaveAlternative) { Text(stringResource(R.string.editor_save)) } },
        dismissButton = { TextButton(onClick = actions.onDismissEditor) { Text(stringResource(R.string.dialog_cancel)) } },
    )
}

@Composable
private fun errorText(error: RequirementError): String = when (error) {
    RequirementError.EmptyGroup -> stringResource(R.string.requirements_error_empty)
    is RequirementError.Cycle -> stringResource(R.string.requirements_error_cycle, error.pathNames.joinToString(" → "))
    RequirementError.SelfReference, is RequirementError.NotInVersion, is RequirementError.DuplicateCondition ->
        stringResource(R.string.requirements_error_invalid)
}

@Composable
private fun EquivalencePickerDialog(data: SubjectRequirements, actions: RequirementsActions) {
    val spacing = UniFlowTheme.spacing
    val existing = data.equivalences.map { it.equivalentCurriculumSubjectId }.toSet()
    AlertDialog(
        onDismissRequest = actions.onDismissEquivalencePicker,
        title = { Text(stringResource(R.string.requirements_choose_equivalence)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
                data.candidates.filter { it.placement.id !in existing }.forEach { candidate ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = spacing.minTouchTarget)
                            .selectable(selected = false, role = Role.RadioButton, onClick = { actions.onPickEquivalence(candidate.placement.id) }),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    ) {
                        RadioButton(selected = false, onClick = null)
                        Text(candidate.subject.name)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = actions.onDismissEquivalencePicker) { Text(stringResource(R.string.dialog_cancel)) } },
    )
}
