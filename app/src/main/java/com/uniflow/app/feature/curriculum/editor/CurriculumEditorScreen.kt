package com.uniflow.app.feature.curriculum.editor

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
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
import com.uniflow.app.domain.model.PeriodType
import com.uniflow.app.domain.usecase.curriculum.BlockReason
import com.uniflow.app.feature.curriculum.plan.CurriculumPlanUi
import com.uniflow.app.feature.curriculum.plan.PlanSectionUi
import com.uniflow.app.feature.curriculum.plan.SubjectRowUi

@get:StringRes
val PeriodType.labelRes: Int
    get() = when (this) {
        PeriodType.SEMESTER -> R.string.period_type_semester
        PeriodType.TRIMESTER -> R.string.period_type_trimester
        PeriodType.QUADRIMESTER -> R.string.period_type_quadrimester
        PeriodType.YEAR -> R.string.period_type_year
        PeriodType.BLOCK -> R.string.period_type_block
        PeriodType.OTHER -> R.string.period_type_other
    }

/** Acciones del editor, agrupadas para no repetir parámetros. */
data class EditorActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onAddPeriod: () -> Unit = {},
    val onEditPeriod: (String) -> Unit = {},
    val onMovePeriod: (String, Int) -> Unit = { _, _ -> },
    val onAddSubject: (periodId: String?) -> Unit = {},
    val onEditSubject: (String) -> Unit = {},
    val onMoveSubject: (String, Int) -> Unit = { _, _ -> },
    val onRequestDelete: (DeleteTarget) -> Unit = {},
    val onConfirmDelete: () -> Unit = {},
    val onDismissDelete: () -> Unit = {},
    val onPeriodNameChange: (String) -> Unit = {},
    val onPeriodTypeChange: (PeriodType) -> Unit = {},
    val onSavePeriod: () -> Unit = {},
    val onDismissPeriodForm: () -> Unit = {},
    val onDismissMessage: () -> Unit = {},
)

@Composable
fun CurriculumEditorScreen(
    onBack: () -> Unit,
    onAddSubject: (versionId: String, periodId: String?) -> Unit,
    onEditSubject: (versionId: String, curriculumSubjectId: String) -> Unit,
    viewModel: CurriculumEditorViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val dialogs by viewModel.dialogs.collectAsStateWithLifecycle()
    CurriculumEditorContent(
        state = state,
        dialogs = dialogs,
        actions = EditorActions(
            onBack = onBack,
            onRetry = viewModel::retry,
            onAddPeriod = viewModel::openNewPeriod,
            onEditPeriod = viewModel::openEditPeriod,
            onMovePeriod = viewModel::movePeriod,
            onAddSubject = { periodId -> (state as? EditorUiState.Content)?.plan?.let { onAddSubject(it.versionId, periodId) } },
            onEditSubject = { id -> (state as? EditorUiState.Content)?.plan?.let { onEditSubject(it.versionId, id) } },
            onMoveSubject = viewModel::moveSubject,
            onRequestDelete = viewModel::requestDelete,
            onConfirmDelete = viewModel::confirmDelete,
            onDismissDelete = viewModel::dismissDelete,
            onPeriodNameChange = viewModel::onPeriodNameChange,
            onPeriodTypeChange = viewModel::onPeriodTypeChange,
            onSavePeriod = viewModel::savePeriod,
            onDismissPeriodForm = viewModel::dismissPeriodForm,
            onDismissMessage = viewModel::dismissMessage,
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CurriculumEditorContent(
    state: EditorUiState,
    dialogs: EditorDialogs,
    actions: EditorActions,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.editor_title)) },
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
            EditorUiState.Loading -> LoadingState(modifier = contentModifier)
            EditorUiState.Error -> ErrorState(
                title = stringResource(R.string.plan_error_title),
                message = stringResource(R.string.plan_error_message),
                onRetry = actions.onRetry,
                modifier = contentModifier,
            )
            EditorUiState.NotEditable -> EmptyState(
                title = stringResource(R.string.editor_not_editable_title),
                message = stringResource(R.string.editor_not_editable_message),
                action = StateAction(stringResource(R.string.action_back), actions.onBack),
                modifier = contentModifier,
            )
            is EditorUiState.Content -> EditorList(state.plan, dialogs.isBusy, actions, contentModifier)
        }
    }

    dialogs.periodForm?.let { PeriodFormDialog(it, actions) }
    dialogs.pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = actions.onDismissDelete,
            title = {
                Text(
                    stringResource(
                        if (target is DeleteTarget.Period) R.string.editor_delete_period_title else R.string.editor_delete_subject_title,
                    ),
                )
            },
            text = {
                Text(
                    stringResource(
                        if (target is DeleteTarget.Period) R.string.editor_delete_period_message else R.string.editor_delete_subject_message,
                        target.name,
                    ),
                )
            },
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
            title = { Text(stringResource(if (message is EditorMessage.Blocked) R.string.editor_blocked_title else R.string.plan_error_title)) },
            text = { Text(messageText(message)) },
            confirmButton = { TextButton(onClick = actions.onDismissMessage) { Text(stringResource(R.string.dialog_accept)) } },
        )
    }
}

@Composable
private fun messageText(message: EditorMessage): String = when (message) {
    EditorMessage.Failed -> stringResource(R.string.editor_action_failed)
    is EditorMessage.Blocked -> {
        val names = message.relatedNames.joinToString(", ")
        when (message.reason) {
            BlockReason.PERIOD_HAS_SUBJECTS -> stringResource(R.string.editor_blocked_period_has_subjects, names)
            BlockReason.SUBJECT_IS_REQUIRED -> stringResource(R.string.editor_blocked_subject_required, names)
            BlockReason.HAS_DEPENDENT_DATA -> stringResource(R.string.editor_blocked_dependent_data)
        }
    }
}

@Composable
private fun EditorList(plan: CurriculumPlanUi, busy: Boolean, actions: EditorActions, modifier: Modifier) {
    val spacing = UniFlowTheme.spacing
    val periodSections = plan.sections.filter { it.periodId != null }
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(spacing.md),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (plan.sections.isEmpty()) {
            item {
                Column(Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    Text(stringResource(R.string.editor_empty_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                    Text(stringResource(R.string.editor_empty_message), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        items(plan.sections, key = { it.periodId ?: "unplaced" }) { section ->
            val index = periodSections.indexOf(section)
            SectionEditor(
                section = section,
                canMoveUp = section.periodId != null && index > 0,
                canMoveDown = section.periodId != null && index in 0 until periodSections.lastIndex,
                busy = busy,
                actions = actions,
                modifier = Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth(),
            )
        }
        item {
            PrimaryButton(
                text = stringResource(R.string.editor_add_period),
                onClick = actions.onAddPeriod,
                enabled = !busy,
                modifier = Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun SectionEditor(
    section: PlanSectionUi,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    busy: Boolean,
    actions: EditorActions,
    modifier: Modifier,
) {
    val spacing = UniFlowTheme.spacing
    val title = section.periodName ?: stringResource(R.string.plan_unplaced_section)
    Card(modifier) {
        Column(Modifier.padding(spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(start = spacing.xs)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                    section.periodType?.let {
                        Text(stringResource(it.labelRes), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                section.periodId?.let { periodId ->
                    ActionIcon(R.drawable.ic_arrow_upward, stringResource(R.string.editor_move_up, title), canMoveUp && !busy) { actions.onMovePeriod(periodId, -1) }
                    ActionIcon(R.drawable.ic_arrow_downward, stringResource(R.string.editor_move_down, title), canMoveDown && !busy) { actions.onMovePeriod(periodId, 1) }
                    // Eliminar está en el diálogo de edición, para no saturar la fila (DESIGN_SYSTEM §7.1).
                    ActionIcon(R.drawable.ic_edit, stringResource(R.string.editor_rename, title), !busy) { actions.onEditPeriod(periodId) }
                }
            }
            section.subjects.forEachIndexed { index, subject ->
                SubjectEditorRow(subject, index > 0, index < section.subjects.lastIndex, busy, actions)
            }
            SecondaryButton(
                text = stringResource(R.string.editor_add_subject),
                onClick = { actions.onAddSubject(section.periodId) },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun SubjectEditorRow(subject: SubjectRowUi, canMoveUp: Boolean, canMoveDown: Boolean, busy: Boolean, actions: EditorActions) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = UniFlowTheme.spacing.minTouchTarget)) {
        // Toda la zona del nombre abre la edición; los iconos quedan para ordenar y eliminar.
        Column(
            Modifier
                .weight(1f)
                .heightIn(min = UniFlowTheme.spacing.minTouchTarget)
                .clickable(enabled = !busy, onClickLabel = stringResource(R.string.editor_rename, subject.name)) {
                    actions.onEditSubject(subject.curriculumSubjectId)
                }
                .padding(start = UniFlowTheme.spacing.xs),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(subject.name, style = MaterialTheme.typography.bodyLarge)
            subject.code?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        ActionIcon(R.drawable.ic_arrow_upward, stringResource(R.string.editor_move_up, subject.name), canMoveUp && !busy) { actions.onMoveSubject(subject.curriculumSubjectId, -1) }
        ActionIcon(R.drawable.ic_arrow_downward, stringResource(R.string.editor_move_down, subject.name), canMoveDown && !busy) { actions.onMoveSubject(subject.curriculumSubjectId, 1) }
        ActionIcon(R.drawable.ic_delete, stringResource(R.string.editor_delete, subject.name), !busy) {
            actions.onRequestDelete(DeleteTarget.Subject(subject.curriculumSubjectId, subject.name))
        }
    }
}

@Composable
private fun ActionIcon(icon: Int, description: String, enabled: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled) {
        Icon(painterResource(icon), contentDescription = description)
    }
}

@Composable
private fun PeriodFormDialog(form: PeriodFormState, actions: EditorActions) {
    val spacing = UniFlowTheme.spacing
    val nameError = stringResource(R.string.editor_period_name_required).takeIf { form.nameRequired }
    AlertDialog(
        onDismissRequest = actions.onDismissPeriodForm,
        title = { Text(stringResource(if (form.periodId == null) R.string.editor_period_dialog_new else R.string.editor_period_dialog_edit)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                OutlinedTextField(
                    value = form.name,
                    onValueChange = actions.onPeriodNameChange,
                    label = { Text(stringResource(R.string.editor_period_name)) },
                    supportingText = { Text(nameError ?: stringResource(R.string.editor_period_name_hint)) },
                    isError = nameError != null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().semantics { if (nameError != null) error(nameError) },
                )
                Text(stringResource(R.string.editor_period_type), style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
                Column(Modifier.selectableGroup()) {
                    PeriodType.entries.forEach { type ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = spacing.minTouchTarget)
                                .selectable(selected = form.type == type, role = Role.RadioButton, onClick = { actions.onPeriodTypeChange(type) }),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                        ) {
                            RadioButton(selected = form.type == type, onClick = null)
                            Text(stringResource(type.labelRes))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = actions.onSavePeriod) { Text(stringResource(R.string.editor_save)) } },
        dismissButton = {
            Row {
                if (form.periodId != null) {
                    TextButton(onClick = { actions.onRequestDelete(DeleteTarget.Period(form.periodId, form.name)) }) {
                        Text(stringResource(R.string.editor_delete_confirm), color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = actions.onDismissPeriodForm) { Text(stringResource(R.string.dialog_cancel)) }
            }
        },
    )
}
