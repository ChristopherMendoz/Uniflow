package com.uniflow.app.feature.curriculum.plan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.component.EmptyState
import com.uniflow.app.core.designsystem.component.ErrorState
import com.uniflow.app.core.designsystem.component.LoadingState
import com.uniflow.app.core.designsystem.component.PrimaryButton
import com.uniflow.app.core.designsystem.component.StateAction
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import com.uniflow.app.feature.records.AttemptStatusLabel

@Composable
fun CurriculumPlanScreen(
    onBack: () -> Unit,
    onOpenSubject: (String) -> Unit,
    onEdit: () -> Unit,
    viewModel: CurriculumPlanViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val actionState by viewModel.actionState.collectAsStateWithLifecycle()
    val fallbackName = stringResource(R.string.plan_title)
    val versionLabel = stringResource(R.string.plan_personal_version_label)
    CurriculumPlanContent(
        state = state,
        actionState = actionState,
        onBack = onBack,
        onOpenSubject = onOpenSubject,
        onCreatePersonal = { viewModel.createPersonalCurriculum(fallbackName, versionLabel) },
        onRetry = viewModel::retry,
        onEdit = onEdit,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CurriculumPlanContent(
    state: CurriculumPlanUiState,
    actionState: PlanActionState,
    onBack: () -> Unit,
    onOpenSubject: (String) -> Unit,
    onCreatePersonal: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    onEdit: () -> Unit = {},
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.plan_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.action_back))
                    }
                },
                actions = {
                    // Solo los pensums personales se editan.
                    if ((state as? CurriculumPlanUiState.Content)?.plan?.isEditable == true) {
                        IconButton(onClick = onEdit) {
                            Icon(painterResource(R.drawable.ic_edit), contentDescription = stringResource(R.string.plan_edit))
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        val contentModifier = Modifier.fillMaxSize().padding(innerPadding)
        when (state) {
            CurriculumPlanUiState.Loading -> LoadingState(modifier = contentModifier, message = stringResource(R.string.plan_loading))
            CurriculumPlanUiState.Error -> ErrorState(
                title = stringResource(R.string.plan_error_title),
                message = stringResource(R.string.plan_error_message),
                onRetry = onRetry,
                modifier = contentModifier,
            )
            CurriculumPlanUiState.NoActiveProgram -> EmptyState(
                title = stringResource(R.string.plan_no_program_title),
                message = stringResource(R.string.plan_no_program_message),
                action = StateAction(stringResource(R.string.action_back), onBack),
                modifier = contentModifier,
            )
            is CurriculumPlanUiState.NoCurriculum -> NoCurriculum(actionState, onCreatePersonal, contentModifier)
            is CurriculumPlanUiState.Content -> if (state.plan.isEmpty) {
                Column(contentModifier) {
                    PlanHeader(state.plan, Modifier.padding(UniFlowTheme.spacing.md))
                    EmptyState(
                        title = stringResource(R.string.plan_empty_title),
                        message = stringResource(R.string.plan_empty_message),
                        action = StateAction(stringResource(R.string.plan_edit), onEdit).takeIf { state.plan.isEditable },
                    )
                }
            } else {
                PlanList(state.plan, onOpenSubject, contentModifier)
            }
        }
    }
}

@Composable
private fun NoCurriculum(actionState: PlanActionState, onCreatePersonal: () -> Unit, modifier: Modifier) {
    Column(modifier) {
        if (actionState.createFailed) {
            Text(
                text = stringResource(R.string.plan_create_personal_failed),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .padding(UniFlowTheme.spacing.md)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        EmptyState(
            title = stringResource(R.string.plan_no_curriculum_title),
            message = stringResource(R.string.plan_no_curriculum_message),
            action = StateAction(stringResource(R.string.plan_create_personal), onCreatePersonal).takeIf { !actionState.isCreating },
        )
    }
}

@Composable
private fun PlanHeader(plan: CurriculumPlanUi, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(UniFlowTheme.spacing.xxs)) {
        plan.programName?.let {
            Text(it, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
        }
        Text(
            text = "${plan.curriculumName} · ${stringResource(R.string.plan_version, plan.versionLabel)}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PlanList(plan: CurriculumPlanUi, onOpenSubject: (String) -> Unit, modifier: Modifier) {
    val spacing = UniFlowTheme.spacing
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(spacing.md),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item { PlanHeader(plan, Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth()) }
        plan.sections.forEachIndexed { index, section ->
            item(key = "section-$index") {
                SectionHeader(section, Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth().padding(top = spacing.md))
            }
            if (section.subjects.isEmpty()) {
                item(key = "section-$index-empty") {
                    Text(
                        text = stringResource(R.string.plan_section_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth(),
                    )
                }
            }
            items(section.subjects, key = { it.curriculumSubjectId }) { subject ->
                SubjectCard(subject, { onOpenSubject(subject.curriculumSubjectId) }, Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth())
            }
        }
    }
}

@Composable
private fun SectionHeader(section: PlanSectionUi, modifier: Modifier) {
    Column(modifier) {
        Text(
            text = section.periodName ?: stringResource(R.string.plan_unplaced_section),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.semantics { heading() },
        )
        if (section.subjects.isNotEmpty()) {
            Text(
                text = if (section.hasUnknownCredits) {
                    pluralStringResource(R.plurals.plan_section_credits_partial, section.knownCredits, section.knownCredits)
                } else {
                    pluralStringResource(R.plurals.plan_section_credits, section.knownCredits, section.knownCredits)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SubjectCard(subject: SubjectRowUi, onClick: () -> Unit, modifier: Modifier) {
    val spacing = UniFlowTheme.spacing
    Card(onClick = onClick, modifier = modifier) {
        Column(Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
            Text(subject.name, style = MaterialTheme.typography.titleSmall)
            // Solo las cursadas muestran estado: marcar todas como "pendiente" sería ruido.
            subject.status?.let { AttemptStatusLabel(it) }
            subject.code?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                text = subject.credits?.let { pluralStringResource(R.plurals.plan_credits, it, it) }
                    ?: stringResource(R.string.plan_credits_unknown),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = if (subject.requirementAlternatives == 0) {
                    stringResource(R.string.plan_no_requirements)
                } else {
                    pluralStringResource(R.plurals.plan_requirement_alternatives, subject.requirementAlternatives, subject.requirementAlternatives)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Preview(name = "Plan · claro", showBackground = true)
@Composable
private fun PlanLightPreview() {
    UniFlowTheme(darkTheme = false) {
        CurriculumPlanContent(
            state = CurriculumPlanUiState.Content(
                CurriculumPlanUi(
                    "Ingeniería de Sistemas", "Pensum 2024", "2024",
                    listOf(
                        PlanSectionUi("Semestre 1", 8, false, listOf(SubjectRowUi("1", "Programación I", "INF-101", 4, 0), SubjectRowUi("2", "Matemática I", null, 4, 0))),
                        PlanSectionUi("Semestre 2", 4, true, listOf(SubjectRowUi("3", "Programación II", null, 4, 2), SubjectRowUi("4", "Seminario", null, null, 1))),
                    ),
                ),
            ),
            actionState = PlanActionState(), onBack = {}, onOpenSubject = {}, onCreatePersonal = {}, onRetry = {},
        )
    }
}

@Preview(name = "Plan · oscuro · sin pensum", showBackground = true)
@Composable
private fun PlanDarkNoCurriculumPreview() {
    UniFlowTheme(darkTheme = true) {
        CurriculumPlanContent(
            state = CurriculumPlanUiState.NoCurriculum("p", "Ingeniería"),
            actionState = PlanActionState(), onBack = {}, onOpenSubject = {}, onCreatePersonal = {}, onRetry = {},
        )
    }
}
