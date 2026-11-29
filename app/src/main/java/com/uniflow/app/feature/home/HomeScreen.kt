package com.uniflow.app.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.component.PrimaryButton
import com.uniflow.app.core.designsystem.component.SecondaryButton
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import com.uniflow.app.domain.model.ActiveProgramState
import com.uniflow.app.domain.model.ProgramStatus
import com.uniflow.app.domain.model.StudentProgram
import com.uniflow.app.domain.model.StudyMode
import com.uniflow.app.domain.usecase.progress.ProgramProgress
import com.uniflow.app.domain.usecase.progress.ProgressState
import com.uniflow.app.feature.programs.ProgramSummary
import java.time.Instant

/** Acciones de navegación que ofrece el inicio. */
data class HomeActions(
    val onOpenPrograms: () -> Unit = {},
    val onChooseProgram: () -> Unit = {},
    val onAddProgram: () -> Unit = {},
    val onOpenPlan: () -> Unit = {},
    val onOpenPeriods: () -> Unit = {},
    val onOpenEligibility: () -> Unit = {},
    val onOpenPlanning: () -> Unit = {},
    val onOpenSchedule: () -> Unit = {},
    val onOpenOrganization: () -> Unit = {},
    val onOpenSettings: () -> Unit = {},
    val onRetry: () -> Unit = {},
)

/**
 * Inicio: saluda con el perfil local y muestra el programa actual (programa activo validado).
 * El dashboard académico del programa llegará en issues posteriores.
 */
@Composable
fun HomeScreen(
    onOpenPrograms: () -> Unit,
    onChooseProgram: () -> Unit,
    onAddProgram: () -> Unit,
    onOpenPlan: () -> Unit,
    onOpenPeriods: () -> Unit,
    onOpenEligibility: () -> Unit,
    onOpenPlanning: () -> Unit,
    onOpenSchedule: () -> Unit = {},
    onOpenOrganization: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    HomeContent(
        state = state,
        actions = HomeActions(
            onOpenPrograms = onOpenPrograms,
            onChooseProgram = onChooseProgram,
            onAddProgram = onAddProgram,
            onOpenPlan = onOpenPlan,
            onOpenPeriods = onOpenPeriods,
            onOpenEligibility = onOpenEligibility,
            onOpenPlanning = onOpenPlanning,
            onOpenSchedule = onOpenSchedule,
            onOpenOrganization = onOpenOrganization,
            onOpenSettings = onOpenSettings,
            onRetry = viewModel::retry,
        ),
    )
}

@Composable
fun HomeContent(state: HomeUiState, actions: HomeActions, modifier: Modifier = Modifier) {
    val spacing = UniFlowTheme.spacing
    Scaffold(modifier = modifier.fillMaxSize()) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.md, vertical = spacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(spacing.lg),
            ) {
                Text(
                    text = state.displayName?.let { stringResource(R.string.home_greeting, it) }
                        ?: stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.semantics { heading() },
                )
                CurrentProgramSection(state.program, state.progress, actions)
                SecondaryButton(
                    text = stringResource(R.string.home_open_programs),
                    onClick = actions.onOpenPrograms,
                    modifier = Modifier.fillMaxWidth(),
                )
                SecondaryButton(
                    text = stringResource(R.string.home_open_settings),
                    onClick = actions.onOpenSettings,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun CurrentProgramSection(content: HomeProgramContent, progress: ProgressState?, actions: HomeActions) {
    val spacing = UniFlowTheme.spacing
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(spacing.md),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            Text(
                text = stringResource(R.string.home_current_program_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            when (content) {
                HomeProgramContent.Loading -> {
                    val loading = stringResource(R.string.state_loading)
                    CircularProgressIndicator(modifier = Modifier.semantics { contentDescription = loading })
                }
                HomeProgramContent.Error -> {
                    Text(stringResource(R.string.home_program_error), color = MaterialTheme.colorScheme.error)
                    SecondaryButton(text = stringResource(R.string.state_retry), onClick = actions.onRetry)
                }
                is HomeProgramContent.Loaded -> when (val state = content.state) {
                    is ActiveProgramState.Selected -> {
                        ProgramSummary(state.program)
                        progress?.let { ProgressSummary(it) }
                        PrimaryButton(text = stringResource(R.string.home_open_plan), onClick = actions.onOpenPlan)
                        SecondaryButton(text = stringResource(R.string.home_open_eligibility), onClick = actions.onOpenEligibility)
                        SecondaryButton(text = stringResource(R.string.home_open_planning), onClick = actions.onOpenPlanning)
                        SecondaryButton(text = stringResource(R.string.home_open_schedule), onClick = actions.onOpenSchedule)
                        SecondaryButton(text = stringResource(R.string.home_open_organization), onClick = actions.onOpenOrganization)
                        SecondaryButton(text = stringResource(R.string.home_open_periods), onClick = actions.onOpenPeriods)
                        SecondaryButton(text = stringResource(R.string.home_change_program), onClick = actions.onChooseProgram)
                    }
                    is ActiveProgramState.NeedsSelection -> {
                        Text(
                            text = stringResource(
                                when (state.reason) {
                                    ActiveProgramState.Reason.NONE_SELECTED -> R.string.home_needs_selection_none
                                    ActiveProgramState.Reason.ARCHIVED -> R.string.home_needs_selection_archived
                                    ActiveProgramState.Reason.MISSING -> R.string.home_needs_selection_missing
                                },
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        PrimaryButton(text = stringResource(R.string.home_choose_program), onClick = actions.onChooseProgram)
                    }
                    ActiveProgramState.NoActivePrograms -> {
                        Text(
                            text = stringResource(R.string.home_no_programs_title),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.semantics { heading() },
                        )
                        Text(
                            text = stringResource(R.string.home_no_programs_message),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        PrimaryButton(text = stringResource(R.string.programs_add), onClick = actions.onAddProgram)
                    }
                }
            }
        }
    }
}

/**
 * Avance del programa actual por asignaturas aprobadas (sin calificaciones ni créditos).
 * Explica su criterio de cálculo (PROJECT_DEFINITION §7.10).
 */
@Composable
private fun ProgressSummary(state: ProgressState) {
    val spacing = UniFlowTheme.spacing
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs), modifier = Modifier.padding(vertical = spacing.xs)) {
        Text(
            stringResource(R.string.home_progress_title),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.semantics { heading() },
        )
        when (state) {
            ProgressState.NoActiveProgram -> Unit
            ProgressState.NoCurriculum -> Text(stringResource(R.string.home_progress_no_plan), style = MaterialTheme.typography.bodyMedium, color = secondary)
            is ProgressState.Ready -> {
                val progress = state.progress
                if (progress.isEmpty) {
                    // Dato incompleto: sin asignaturas no hay base para un porcentaje.
                    Text(stringResource(R.string.home_progress_empty_plan), style = MaterialTheme.typography.bodyMedium, color = secondary)
                } else {
                    val summary = pluralStringResource(
                        R.plurals.home_progress_summary, progress.totalSubjects, progress.percent, progress.approved, progress.totalSubjects,
                    )
                    LinearProgressIndicator(
                        progress = { progress.fraction },
                        modifier = Modifier.fillMaxWidth().semantics { contentDescription = summary },
                    )
                    Text(summary, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        stringResource(R.string.home_progress_breakdown, progress.inProgress, progress.toRetake, progress.pending),
                        style = MaterialTheme.typography.bodyMedium,
                        color = secondary,
                    )
                    Text(stringResource(R.string.home_progress_criterion), style = MaterialTheme.typography.bodySmall, color = secondary)
                }
            }
        }
    }
}

private val previewProgram = StudentProgram(
    id = "1", studentId = "p", customProgramName = "Ingeniería en Sistemas", studyMode = StudyMode.SATURDAY,
    status = ProgramStatus.ACTIVE, startDate = null, expectedEndDate = null, createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH,
)

@Preview(name = "Inicio · claro", showBackground = true)
@Composable
private fun HomeLightPreview() {
    UniFlowTheme(darkTheme = false) {
        HomeContent(
            state = HomeUiState(
                "Ana",
                HomeProgramContent.Loaded(ActiveProgramState.Selected(previewProgram)),
                ProgressState.Ready(ProgramProgress(totalSubjects = 56, approved = 12, inProgress = 5, toRetake = 1, pending = 38)),
            ),
            actions = HomeActions(),
        )
    }
}

@Preview(name = "Inicio · oscuro · elegir", showBackground = true)
@Composable
private fun HomeDarkPreview() {
    UniFlowTheme(darkTheme = true) {
        HomeContent(
            state = HomeUiState("Ana", HomeProgramContent.Loaded(ActiveProgramState.NeedsSelection(ActiveProgramState.Reason.ARCHIVED))),
            actions = HomeActions(),
        )
    }
}
