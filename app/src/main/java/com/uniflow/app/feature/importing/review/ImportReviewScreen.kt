package com.uniflow.app.feature.importing.review

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.component.EmptyState
import com.uniflow.app.core.designsystem.component.ErrorState
import com.uniflow.app.core.designsystem.component.LoadingState
import com.uniflow.app.core.designsystem.component.PrimaryButton
import com.uniflow.app.core.designsystem.component.StateAction
import com.uniflow.app.core.designsystem.component.StatusPill
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import com.uniflow.app.domain.model.ExtractedPeriod
import com.uniflow.app.domain.model.ExtractedSubject
import com.uniflow.app.domain.model.ExtractionResult
import com.uniflow.app.domain.model.PeriodType
import com.uniflow.app.domain.model.RequirementKind
import com.uniflow.app.domain.usecase.importing.DraftProblem
import com.uniflow.app.domain.usecase.importing.ImportNameSuggestions
import com.uniflow.app.feature.curriculum.editor.labelRes
import com.uniflow.app.feature.importing.warningText

/** Correcciones de la revisión, agrupadas para no repetir parámetros. */
data class ImportReviewActions(
    val onRenameCurriculum: (String) -> Unit = {},
    val onEditPeriod: (periodKey: String, name: String, type: PeriodType) -> Unit = { _, _, _ -> },
    val onSetMissingPeriodTypes: (PeriodType) -> Unit = {},
    val onEditSubject: (subjectKey: String, name: String, code: String?, periodKey: String?) -> Unit = { _, _, _, _ -> },
    val onMarkReviewed: (String) -> Unit = {},
    val onSetSkipped: (String, Boolean) -> Unit = { _, _ -> },
    val onRemoveRequirement: (subjectKey: String, index: Int) -> Unit = { _, _ -> },
    val onResolveRequirement: (subjectKey: String, index: Int, requiredKey: String) -> Unit = { _, _, _ -> },
    val onSetRequirementKind: (subjectKey: String, index: Int, kind: RequirementKind) -> Unit = { _, _, _ -> },
    val onAddRequirement: (subjectKey: String, requiredKey: String, kind: RequirementKind) -> Unit = { _, _, _ -> },
    val onConfirm: () -> Unit = {},
    val onDiscard: () -> Unit = {},
    val onRetry: () -> Unit = {},
)

@Composable
fun ImportReviewScreen(onFinished: () -> Unit, viewModel: ImportReviewViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val outcome by viewModel.outcome.collectAsStateWithLifecycle()
    val currentOnFinished by rememberUpdatedState(onFinished)
    LaunchedEffect(outcome) {
        if (outcome != null) currentOnFinished()
    }
    val versionLabel = stringResource(R.string.plan_personal_version_label)
    ImportReviewContent(
        state = state,
        onClose = onFinished,
        actions = ImportReviewActions(
            onRenameCurriculum = viewModel::onRenameCurriculum,
            onEditPeriod = viewModel::onEditPeriod,
            onSetMissingPeriodTypes = viewModel::onSetMissingPeriodTypes,
            onEditSubject = viewModel::onEditSubject,
            onMarkReviewed = viewModel::onMarkReviewed,
            onSetSkipped = viewModel::onSetSkipped,
            onRemoveRequirement = viewModel::onRemoveRequirement,
            onResolveRequirement = viewModel::onResolveRequirement,
            onSetRequirementKind = viewModel::onSetRequirementKind,
            onAddRequirement = viewModel::onAddRequirement,
            onConfirm = { viewModel.onConfirm(versionLabel) },
            onDiscard = viewModel::onDiscard,
            onRetry = viewModel::retry,
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportReviewContent(state: ImportReviewUiState, onClose: () -> Unit, actions: ImportReviewActions, modifier: Modifier = Modifier) {
    var showDiscard by rememberSaveable { mutableStateOf(false) }
    var showConfirm by rememberSaveable { mutableStateOf(false) }
    var editingPeriod by rememberSaveable { mutableStateOf<String?>(null) }
    var editingSubject by rememberSaveable { mutableStateOf<String?>(null) }
    val ready = state as? ImportReviewUiState.Ready

    // Salir de una revisión abierta pide confirmación: se perdería lo corregido.
    BackHandler(enabled = ready != null) { showDiscard = true }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.import_review_title)) },
                navigationIcon = {
                    IconButton(onClick = { if (state is ImportReviewUiState.NotFound) onClose() else showDiscard = true }) {
                        Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.import_review_close))
                    }
                },
            )
        },
        bottomBar = { ready?.let { ConfirmBar(it, onConfirm = { showConfirm = true }) } },
    ) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding)) {
            when (state) {
                ImportReviewUiState.Loading -> LoadingState(message = stringResource(R.string.import_review_loading))
                ImportReviewUiState.NotFound -> EmptyState(
                    title = stringResource(R.string.import_review_not_found_title),
                    message = stringResource(R.string.import_review_not_found_message),
                    action = StateAction(stringResource(R.string.import_review_back), onClose),
                )
                ImportReviewUiState.Error -> ErrorState(
                    title = stringResource(R.string.import_review_error_title),
                    message = stringResource(R.string.import_review_error_message),
                    onRetry = actions.onRetry,
                )
                is ImportReviewUiState.Ready -> ReviewList(
                    state = state,
                    actions = actions,
                    onEditPeriod = { editingPeriod = it },
                    onEditSubject = { editingSubject = it },
                )
            }
        }
    }

    if (showDiscard) {
        AlertDialog(
            onDismissRequest = { showDiscard = false },
            title = { Text(stringResource(R.string.import_review_discard_title)) },
            text = { Text(stringResource(R.string.import_review_discard_message)) },
            confirmButton = {
                TextButton(onClick = { showDiscard = false; if (ready != null) actions.onDiscard() else onClose() }) {
                    Text(stringResource(R.string.import_review_discard_confirm), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { showDiscard = false }) { Text(stringResource(R.string.import_review_keep)) } },
        )
    }
    if (showConfirm && ready != null) {
        val counts = Counts.of(ready.draft)
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            title = { Text(stringResource(R.string.import_review_confirm_title)) },
            text = { Text(stringResource(R.string.import_review_confirm_message, counts.periods, counts.subjects, counts.requirements)) },
            confirmButton = { TextButton(onClick = { showConfirm = false; actions.onConfirm() }) { Text(stringResource(R.string.import_review_save)) } },
            dismissButton = { TextButton(onClick = { showConfirm = false }) { Text(stringResource(R.string.dialog_cancel)) } },
        )
    }
    ready?.draft?.curriculum?.periods?.firstOrNull { it.key == editingPeriod }?.let { period ->
        PeriodDialog(period, onDismiss = { editingPeriod = null }, onSave = { name, type -> actions.onEditPeriod(period.key, name, type); editingPeriod = null })
    }
    ready?.draft?.curriculum?.allSubjects?.firstOrNull { it.key == editingSubject }?.let { subject ->
        SubjectDialog(subject, ready, actions, onDismiss = { editingSubject = null })
    }
}

/** Totales de lo que se guardará (sin las asignaturas omitidas). */
private data class Counts(val periods: Int, val subjects: Int, val requirements: Int) {
    companion object {
        fun of(draft: ExtractionResult): Counts {
            val included = draft.curriculum.allSubjects.filterNot { it.skipped }
            return Counts(
                periods = draft.curriculum.periods.count { p -> p.subjects.any { !it.skipped } },
                subjects = included.size,
                requirements = included.sumOf { it.requirements.size },
            )
        }
    }
}

@Composable
private fun ReviewList(state: ImportReviewUiState.Ready, actions: ImportReviewActions, onEditPeriod: (String) -> Unit, onEditSubject: (String) -> Unit) {
    val spacing = UniFlowTheme.spacing
    val draft = state.draft
    val names = draft.curriculum.allSubjects.associate { it.key to it.name.value.orEmpty() }
    val flagged = flaggedSubjects(state)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(spacing.md),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item { SummaryCard(draft, flagged.size, actions.onRenameCurriculum) }
        if (state.problems.isNotEmpty()) item { ProblemsCard(state.problems, draft) }
        if (draft.warnings.isNotEmpty()) item { WarningsCard(draft) }
        if (draft.curriculum.periods.any { p -> p.periodType == null && p.subjects.any { !it.skipped } }) {
            item { MissingTypesCard(actions.onSetMissingPeriodTypes) }
        }
        for (period in draft.curriculum.periods) {
            item(key = "period-${period.key}") { PeriodHeader(period, onEdit = { onEditPeriod(period.key) }) }
            items(period.subjects, key = { "subject-${it.key}" }) { subject ->
                SubjectRow(subject, names, subject.key in flagged, ImportNameSuggestions.suggestion(draft, subject.key), onClick = { onEditSubject(subject.key) })
            }
        }
        if (draft.curriculum.unassigned.isNotEmpty()) {
            item(key = "unassigned") { SectionTitle(stringResource(R.string.import_review_unassigned)) }
            items(draft.curriculum.unassigned, key = { "subject-${it.key}" }) { subject ->
                SubjectRow(subject, names, subject.key in flagged, suggestion = null, onClick = { onEditSubject(subject.key) })
            }
        }
    }
}

/** Asignaturas a revisar: datos dudosos de la extracción o un problema que impide guardar. */
private fun flaggedSubjects(state: ImportReviewUiState.Ready): Set<String> {
    val doubtful = state.draft.curriculum.allSubjects.filter { s ->
        !s.skipped && (s.name.needsReview || s.code.needsReview || s.requirements.any { it.reference.needsReview })
    }.map { it.key }
    val withProblems = state.problems.flatMap { problem ->
        when (problem) {
            is DraftProblem.SubjectWithoutName -> listOf(problem.subjectKey)
            is DraftProblem.UnresolvedRequirement -> listOf(problem.subjectKey)
            is DraftProblem.RequiresSkipped -> listOf(problem.subjectKey)
            is DraftProblem.SelfRequirement -> listOf(problem.subjectKey)
            is DraftProblem.DuplicateCode -> listOf(problem.subjectKey)
            is DraftProblem.DuplicateNameInPeriod -> listOf(problem.subjectKey)
            is DraftProblem.Cycle -> problem.subjectKeys
            else -> emptyList()
        }
    }
    return (doubtful + withProblems).toSet()
}

@Composable
private fun SummaryCard(draft: ExtractionResult, flagged: Int, onRename: (String) -> Unit) {
    val spacing = UniFlowTheme.spacing
    val counts = Counts.of(draft)
    Card(Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth()) {
        Column(Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            Text(stringResource(R.string.import_review_intro, draft.documentName), style = MaterialTheme.typography.bodyMedium)
            // El nombre se edita en el campo; se aplica al borrador en cada cambio.
            OutlinedTextField(
                value = draft.curriculum.name.value.orEmpty(),
                onValueChange = onRename,
                label = { Text(stringResource(R.string.import_review_curriculum_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                listOf(
                    pluralStringResource(R.plurals.import_interpretation_periods, counts.periods, counts.periods),
                    pluralStringResource(R.plurals.import_interpretation_subjects, counts.subjects, counts.subjects),
                    pluralStringResource(R.plurals.import_interpretation_requirements, counts.requirements, counts.requirements),
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (flagged > 0) {
                Text("⚠ ${pluralStringResource(R.plurals.import_review_flagged, flagged, flagged)}", style = MaterialTheme.typography.bodyMedium)
            }
            if (draft.isPartial) Text("⚠ ${stringResource(R.string.import_warning_partial)}", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun ProblemsCard(problems: List<DraftProblem>, draft: ExtractionResult) {
    val spacing = UniFlowTheme.spacing
    Card(
        Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Column(Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            Text(
                stringResource(R.string.import_review_problems_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.semantics { heading() },
            )
            problems.take(MAX_LISTED).forEach { problem ->
                Text("• ${problemText(problem, draft)}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer)
            }
            if (problems.size > MAX_LISTED) {
                Text(stringResource(R.string.import_review_more, problems.size - MAX_LISTED), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
            }
        }
    }
}

@Composable
private fun problemText(problem: DraftProblem, draft: ExtractionResult): String {
    val subjects = draft.curriculum.allSubjects.associateBy { it.key }
    val periods = draft.curriculum.periods.associateBy { it.key }
    fun subject(key: String) = subjects[key]?.name?.value?.takeIf { it.isNotBlank() } ?: "—"
    fun period(key: String) = periods[key]?.name?.value?.takeIf { it.isNotBlank() } ?: "—"
    return when (problem) {
        DraftProblem.CurriculumNameMissing -> stringResource(R.string.import_problem_curriculum_name)
        DraftProblem.NothingToImport -> stringResource(R.string.import_problem_nothing)
        is DraftProblem.PeriodWithoutName -> stringResource(R.string.import_problem_period_name)
        is DraftProblem.PeriodWithoutType -> stringResource(R.string.import_problem_period_type, period(problem.periodKey))
        is DraftProblem.SubjectWithoutName -> stringResource(R.string.import_problem_subject_name)
        is DraftProblem.UnresolvedRequirement -> stringResource(R.string.import_problem_unresolved, subject(problem.subjectKey))
        is DraftProblem.RequiresSkipped -> stringResource(R.string.import_problem_requires_skipped, subject(problem.subjectKey), subject(problem.requiredKey))
        is DraftProblem.SelfRequirement -> stringResource(R.string.import_problem_self, subject(problem.subjectKey))
        is DraftProblem.DuplicateCode -> stringResource(R.string.import_problem_duplicate_code, subject(problem.subjectKey))
        is DraftProblem.DuplicateNameInPeriod -> stringResource(R.string.import_problem_duplicate_name, subject(problem.subjectKey))
        is DraftProblem.Cycle -> stringResource(R.string.import_problem_cycle, problem.subjectKeys.joinToString(" → ") { subject(it) })
    }
}

@Composable
private fun WarningsCard(draft: ExtractionResult) {
    val spacing = UniFlowTheme.spacing
    Card(Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth()) {
        Column(Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            Text(stringResource(R.string.import_review_warnings_title), style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
            draft.warnings.groupingBy { it.code }.eachCount().forEach { (code, count) ->
                Text("⚠ ${warningText(code, count)}", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MissingTypesCard(onChoose: (PeriodType) -> Unit) {
    val spacing = UniFlowTheme.spacing
    Card(Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth()) {
        Column(Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            Text(stringResource(R.string.import_review_types_title), style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
            Text(stringResource(R.string.import_review_types_message), style = MaterialTheme.typography.bodyMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                PeriodType.entries.forEach { type ->
                    FilterChip(selected = false, onClick = { onChoose(type) }, label = { Text(stringResource(type.labelRes)) })
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.widthIn(max = UniFlowTheme.spacing.maxContentWidth).fillMaxWidth().padding(top = UniFlowTheme.spacing.sm).semantics { heading() },
    )
}

@Composable
private fun PeriodHeader(period: ExtractedPeriod, onEdit: () -> Unit) {
    val spacing = UniFlowTheme.spacing
    Row(
        Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth().padding(top = spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(period.name.value ?: "—", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            Text(
                period.periodType?.let { stringResource(it.labelRes) } ?: stringResource(R.string.import_review_type_missing),
                style = MaterialTheme.typography.bodySmall,
                color = if (period.periodType == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onEdit) {
            Icon(painterResource(R.drawable.ic_edit), contentDescription = stringResource(R.string.import_review_edit_period, period.name.value ?: ""))
        }
    }
}

@Composable
private fun SubjectRow(subject: ExtractedSubject, names: Map<String, String>, flagged: Boolean, suggestion: String?, onClick: () -> Unit) {
    val spacing = UniFlowTheme.spacing
    Card(onClick = onClick, modifier = Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth()) {
        Column(Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                Text(
                    subject.name.value?.takeIf { it.isNotBlank() } ?: stringResource(R.string.import_review_no_name),
                    style = MaterialTheme.typography.titleSmall,
                    textDecoration = if (subject.skipped) TextDecoration.LineThrough else null,
                    color = if (subject.skipped) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                when {
                    subject.skipped -> StatusPill(stringResource(R.string.import_review_skipped), MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
                    flagged -> StatusPill(stringResource(R.string.import_review_check), MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
                }
            }
            subject.code.value?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (suggestion != null && !subject.skipped) {
                Text(stringResource(R.string.import_review_suggestion, suggestion), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
            if (subject.requirements.isNotEmpty() && !subject.skipped) {
                val labels = subject.requirements.map { requirementLabel(it.resolvedSubjectKey?.let(names::get) ?: it.reference.value, it.kind) }
                Text(
                    stringResource(R.string.import_review_requires, labels.joinToString(", ")),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun requirementLabel(name: String?, kind: RequirementKind): String = stringResource(
    when (kind) {
        RequirementKind.PASSED -> R.string.requirements_kind_passed_for
        RequirementKind.TAKEN -> R.string.requirements_kind_taken_for
        RequirementKind.CONCURRENT -> R.string.requirements_kind_concurrent_for
    },
    name ?: "—",
)

@Composable
private fun ConfirmBar(state: ImportReviewUiState.Ready, onConfirm: () -> Unit) {
    val spacing = UniFlowTheme.spacing
    Surface(tonalElevation = 3.dp) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(spacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing.xs),
        ) {
            if (state.problems.isNotEmpty()) {
                Text(pluralStringResource(R.plurals.import_review_resolve, state.problems.size, state.problems.size), style = MaterialTheme.typography.bodySmall)
            }
            if (state.confirmFailed) {
                Text(stringResource(R.string.import_review_confirm_failed), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
            if (state.saveFailed) {
                Text(stringResource(R.string.import_review_save_failed), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            PrimaryButton(
                text = stringResource(if (state.isConfirming) R.string.import_review_saving else R.string.import_review_save),
                onClick = onConfirm,
                enabled = state.problems.isEmpty() && !state.isConfirming,
                modifier = Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth(),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PeriodDialog(period: ExtractedPeriod, onDismiss: () -> Unit, onSave: (String, PeriodType) -> Unit) {
    var name by rememberSaveable(period.key) { mutableStateOf(period.name.value.orEmpty()) }
    var type by rememberSaveable(period.key) { mutableStateOf(period.periodType) }
    val spacing = UniFlowTheme.spacing
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.import_review_period_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(stringResource(R.string.import_review_period_name)) }, singleLine = true)
                Text(stringResource(R.string.import_review_period_type), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    PeriodType.entries.forEach { option ->
                        FilterChip(selected = type == option, onClick = { type = option }, label = { Text(stringResource(option.labelRes)) })
                    }
                }
            }
        },
        confirmButton = {
            val chosen = type
            TextButton(onClick = { if (chosen != null) onSave(name, chosen) }, enabled = name.isNotBlank() && chosen != null) {
                Text(stringResource(R.string.editor_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) } },
    )
}

/**
 * Corregir una asignatura: nombre, código y período se aplican al guardar; los requisitos y
 * omitirla se aplican al momento (se ven reflejados en el diálogo).
 */
@Composable
private fun SubjectDialog(subject: ExtractedSubject, state: ImportReviewUiState.Ready, actions: ImportReviewActions, onDismiss: () -> Unit) {
    val spacing = UniFlowTheme.spacing
    val curriculum = state.draft.curriculum
    val currentPeriod = curriculum.periods.firstOrNull { p -> p.subjects.any { it.key == subject.key } }?.key
    var name by rememberSaveable(subject.key) { mutableStateOf(subject.name.value.orEmpty()) }
    var code by rememberSaveable(subject.key) { mutableStateOf(subject.code.value.orEmpty()) }
    var periodKey by rememberSaveable(subject.key) { mutableStateOf(currentPeriod) }
    val others = curriculum.allSubjects.filter { it.key != subject.key }
    val names = curriculum.allSubjects.associate { it.key to it.name.value.orEmpty() }
    val groups = subject.requirements.map { it.group }.distinct().size

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.import_review_subject_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(stringResource(R.string.subject_form_name)) }, singleLine = true)
                // Serie numerada (Matemática I, II…): se propone el número que sigue a la anterior.
                ImportNameSuggestions.suggestion(state.draft, subject.key)?.takeIf { it != name.trim() }?.let { suggestion ->
                    TextButton(onClick = { name = suggestion }) { Text(stringResource(R.string.import_review_use_suggestion, suggestion)) }
                }
                OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text(stringResource(R.string.import_review_code)) }, singleLine = true)
                PeriodPicker(curriculum.periods, periodKey, onPick = { periodKey = it })
                subject.name.source?.let { source ->
                    val page = source.page
                    if (page != null && !source.text.isNullOrBlank()) {
                        Text(stringResource(R.string.import_review_source, page, source.text), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                HorizontalDivider()
                Text(stringResource(R.string.import_review_requirements), style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
                if (subject.requirements.isEmpty()) {
                    Text(stringResource(R.string.import_review_no_requirements), style = MaterialTheme.typography.bodySmall)
                }
                subject.requirements.forEachIndexed { index, requirement ->
                    RequirementRow(
                        label = requirement.resolvedSubjectKey?.let(names::get),
                        reference = requirement.reference.value,
                        kind = requirement.kind,
                        group = requirement.group.takeIf { groups > 1 },
                        candidates = others,
                        onKind = { actions.onSetRequirementKind(subject.key, index, it) },
                        onResolve = { actions.onResolveRequirement(subject.key, index, it) },
                        onRemove = { actions.onRemoveRequirement(subject.key, index) },
                    )
                }
                SubjectMenuButton(stringResource(R.string.import_review_add_requirement), others) { actions.onAddRequirement(subject.key, it, RequirementKind.PASSED) }
                HorizontalDivider()
                TextButton(onClick = { actions.onSetSkipped(subject.key, !subject.skipped) }) {
                    Text(stringResource(if (subject.skipped) R.string.import_review_include else R.string.import_review_skip))
                }
                if (!subject.skipped) {
                    TextButton(onClick = { actions.onMarkReviewed(subject.key) }) { Text(stringResource(R.string.import_review_looks_good)) }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { actions.onEditSubject(subject.key, name, code, periodKey); onDismiss() },
                enabled = name.isNotBlank(),
            ) { Text(stringResource(R.string.editor_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.import_review_close_dialog)) } },
    )
}

@Composable
private fun RequirementRow(
    label: String?,
    reference: String?,
    kind: RequirementKind,
    group: Int?,
    candidates: List<ExtractedSubject>,
    onKind: (RequirementKind) -> Unit,
    onResolve: (String) -> Unit,
    onRemove: () -> Unit,
) {
    Column {
        group?.let { Text(stringResource(R.string.import_review_option, it), style = MaterialTheme.typography.labelSmall) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                label ?: stringResource(R.string.import_review_unresolved, reference ?: "—"),
                style = MaterialTheme.typography.bodyMedium,
                color = if (label == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onRemove) {
                Icon(painterResource(R.drawable.ic_delete), contentDescription = stringResource(R.string.import_review_remove_requirement, label ?: reference ?: ""))
            }
        }
        Row {
            // Cada toque pasa al tipo siguiente: aprobada → cursada → a la vez → aprobada.
            TextButton(onClick = { onKind(RequirementKind.entries[(kind.ordinal + 1) % RequirementKind.entries.size]) }) {
                Text(
                    stringResource(
                        when (kind) {
                            RequirementKind.PASSED -> R.string.requirements_kind_passed
                            RequirementKind.TAKEN -> R.string.requirements_kind_taken
                            RequirementKind.CONCURRENT -> R.string.requirements_kind_concurrent
                        },
                    ),
                )
            }
            SubjectMenuButton(stringResource(if (label == null) R.string.import_review_choose_subject else R.string.import_review_change_subject), candidates, onResolve)
        }
    }
}

@Composable
private fun SubjectMenuButton(text: String, subjects: List<ExtractedSubject>, onPick: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { expanded = true }) { Text(text) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            subjects.filterNot { it.skipped }.forEach { option ->
                DropdownMenuItem(text = { Text(option.name.value ?: "—") }, onClick = { expanded = false; onPick(option.key) })
            }
        }
    }
}

@Composable
private fun PeriodPicker(periods: List<ExtractedPeriod>, selected: String?, onPick: (String?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val current = periods.firstOrNull { it.key == selected }?.name?.value ?: stringResource(R.string.import_review_unassigned)
    Box {
        TextButton(onClick = { expanded = true }) { Text(stringResource(R.string.import_review_period_of, current)) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            periods.forEach { period ->
                DropdownMenuItem(text = { Text(period.name.value ?: "—") }, onClick = { expanded = false; onPick(period.key) })
            }
            DropdownMenuItem(text = { Text(stringResource(R.string.import_review_unassigned)) }, onClick = { expanded = false; onPick(null) })
        }
    }
}

private const val MAX_LISTED = 8
