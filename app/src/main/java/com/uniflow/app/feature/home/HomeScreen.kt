package com.uniflow.app.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.uniflow.app.core.designsystem.component.BrandBackground
import com.uniflow.app.core.designsystem.component.LightStatusBarIcons
import com.uniflow.app.core.designsystem.component.ProgressRing
import com.uniflow.app.core.designsystem.component.StatusPill
import com.uniflow.app.core.designsystem.component.UniFlowLogo
import com.uniflow.app.core.designsystem.component.UniFlowWordmark
import com.uniflow.app.core.designsystem.component.actionGradient
import com.uniflow.app.core.designsystem.theme.BrandColors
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
import com.uniflow.app.core.designsystem.adaptive.WindowWidthClass
import com.uniflow.app.core.designsystem.adaptive.currentWindowWidthClass
import com.uniflow.app.core.designsystem.component.PrimaryButton
import com.uniflow.app.core.designsystem.component.SecondaryButton
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import com.uniflow.app.domain.model.ActiveProgramState
import com.uniflow.app.domain.usecase.dashboard.DashboardState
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
    /** Completa o reabre una tarea desde el panel (#42). */
    val onToggleTask: (taskId: String, done: Boolean) -> Unit = { _, _ -> },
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
            onToggleTask = viewModel::setTaskDone,
        ),
    )
}

@Composable
fun HomeContent(state: HomeUiState, actions: HomeActions, modifier: Modifier = Modifier) {
    val spacing = UniFlowTheme.spacing
    val selected = ((state.program as? HomeProgramContent.Loaded)?.state as? ActiveProgramState.Selected)?.program
    LightStatusBarIcons()
    // La cabecera de marca llega bajo la barra de estado; cada bloque respeta el ancho máximo.
    Scaffold(modifier = modifier.fillMaxSize(), contentWindowInsets = WindowInsets(0)) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            HomeHero(state.displayName, selected, actions)
            // Ventana expandida (#147): avance y accesos a un lado, próximos eventos al otro.
            val twoColumns = currentWindowWidthClass() == WindowWidthClass.EXPANDED
            Column(
                modifier = Modifier
                    .widthIn(max = if (twoColumns) spacing.maxContentWidth * 2 else spacing.maxContentWidth)
                    .fillMaxWidth()
                    .padding(horizontal = spacing.md, vertical = spacing.lg),
                verticalArrangement = Arrangement.spacedBy(spacing.lg),
            ) {
                when (val content = state.program) {
                    HomeProgramContent.Loading -> {
                        val loading = stringResource(R.string.state_loading)
                        CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally).semantics { contentDescription = loading })
                    }
                    HomeProgramContent.Error -> Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                            Text(stringResource(R.string.home_program_error), color = MaterialTheme.colorScheme.error)
                            SecondaryButton(text = stringResource(R.string.state_retry), onClick = actions.onRetry)
                        }
                    }
                    is HomeProgramContent.Loaded -> when (val programState = content.state) {
                        is ActiveProgramState.Selected -> if (twoColumns) {
                            Row(horizontalArrangement = Arrangement.spacedBy(spacing.lg)) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.lg)) {
                                    state.progress?.let { ProgressCard(it) }
                                    QuickActions(actions)
                                }
                                Column(Modifier.weight(1f)) {
                                    (state.dashboard as? DashboardState.Ready)?.let { UpcomingEvents(it.dashboard, state, actions) }
                                }
                            }
                        } else {
                            state.progress?.let { ProgressCard(it) }
                            QuickActions(actions)
                            (state.dashboard as? DashboardState.Ready)?.let { UpcomingEvents(it.dashboard, state, actions) }
                        }
                        is ActiveProgramState.NeedsSelection -> NoProgramCard(
                            title = stringResource(R.string.home_current_program_title),
                            message = stringResource(
                                when (programState.reason) {
                                    ActiveProgramState.Reason.NONE_SELECTED -> R.string.home_needs_selection_none
                                    ActiveProgramState.Reason.ARCHIVED -> R.string.home_needs_selection_archived
                                    ActiveProgramState.Reason.MISSING -> R.string.home_needs_selection_missing
                                },
                            ),
                            action = stringResource(R.string.home_choose_program),
                            onAction = actions.onChooseProgram,
                        )
                        ActiveProgramState.NoActivePrograms -> NoProgramCard(
                            title = stringResource(R.string.home_no_programs_title),
                            message = stringResource(R.string.home_no_programs_message),
                            action = stringResource(R.string.programs_add),
                            onAction = actions.onAddProgram,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Cabecera de marca (#4): logo y nombre, saludo, lema y, si hay programa actual, su tarjeta con
 * el acceso para cambiarlo. Siempre oscura, también en tema claro, como en el diseño aprobado.
 */
@Composable
private fun HomeHero(displayName: String?, program: StudentProgram?, actions: HomeActions) {
    val spacing = UniFlowTheme.spacing
    BrandBackground(Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))) {
        Column(
            Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = spacing.maxContentWidth)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = spacing.md, vertical = spacing.lg),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                UniFlowLogo(height = 36.dp)
                UniFlowWordmark(style = MaterialTheme.typography.titleLarge, color = BrandColors.White)
            }
            Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                Text(
                    text = displayName?.let { stringResource(R.string.home_greeting, it) } ?: stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineMedium,
                    color = BrandColors.White,
                    modifier = Modifier.semantics { heading() },
                )
                Text(stringResource(R.string.brand_tagline), style = MaterialTheme.typography.bodyLarge, color = BrandColors.OnNavyVariant)
            }
            program?.let { ProgramCard(it, actions) }
        }
    }
}

/** Programa actual sobre el degradado de acción, con su estado en texto y el acceso para cambiarlo. */
@Composable
private fun ProgramCard(program: StudentProgram, actions: HomeActions) {
    val spacing = UniFlowTheme.spacing
    Column(
        Modifier.fillMaxWidth().actionGradient(MaterialTheme.shapes.large).padding(spacing.md),
        verticalArrangement = Arrangement.spacedBy(spacing.xs),
    ) {
        Text(
            stringResource(R.string.home_current_program_title),
            style = MaterialTheme.typography.labelMedium,
            color = BrandColors.OnNavyVariant,
        )
        Text(
            program.customProgramName ?: stringResource(R.string.programs_unnamed),
            style = MaterialTheme.typography.titleLarge,
            color = BrandColors.White,
            modifier = Modifier.semantics { heading() },
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusPill(
                stringResource(R.string.home_program_active),
                containerColor = BrandColors.Green,
                contentColor = BrandColors.White,
            )
            Spacer(Modifier.weight(1f))
            TextButton(onClick = actions.onChooseProgram, colors = ButtonDefaults.textButtonColors(contentColor = BrandColors.White)) {
                Text(stringResource(R.string.home_change_program))
                Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null)
            }
        }
    }
}

@Composable
private fun NoProgramCard(title: String, message: String, action: String, onAction: () -> Unit) {
    val spacing = UniFlowTheme.spacing
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(spacing.lg), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            PrimaryButton(text = action, onClick = onAction, modifier = Modifier.fillMaxWidth())
        }
    }
}

/**
 * Avance del programa actual por asignaturas aprobadas (sin calificaciones ni créditos), con un
 * anillo y tres cifras. Explica su criterio de cálculo (PROJECT_DEFINITION §7.10).
 */
@Composable
private fun ProgressCard(state: ProgressState) {
    val spacing = UniFlowTheme.spacing
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            Text(stringResource(R.string.home_progress_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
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
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
                            ProgressRing(progress.fraction, description = summary, size = 112.dp) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(stringResource(R.string.home_progress_percent, progress.percent), style = MaterialTheme.typography.headlineSmall)
                                    Text(stringResource(R.string.home_progress_completed), style = MaterialTheme.typography.labelSmall, color = secondary)
                                }
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                                ProgressStat(R.drawable.ic_check_circle, UniFlowTheme.semantic.success, progress.approved, R.string.home_stat_approved)
                                ProgressStat(R.drawable.ic_hourglass_empty, MaterialTheme.colorScheme.tertiary, progress.inProgress, R.string.home_stat_in_progress)
                                ProgressStat(R.drawable.ic_schedule, UniFlowTheme.semantic.warning, progress.pending + progress.toRetake, R.string.home_stat_pending)
                            }
                        }
                        Text(summary, style = MaterialTheme.typography.bodyMedium)
                        if (progress.toRetake > 0) {
                            Text(pluralStringResource(R.plurals.home_stat_to_retake, progress.toRetake, progress.toRetake), style = MaterialTheme.typography.bodySmall, color = secondary)
                        }
                        Text(stringResource(R.string.home_progress_criterion), style = MaterialTheme.typography.bodySmall, color = secondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun ProgressStat(@DrawableRes icon: Int, tint: Color, value: Int, @StringRes label: Int) {
    val text = stringResource(label)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(UniFlowTheme.spacing.xs)) {
        Icon(painterResource(icon), contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Text("$value", style = MaterialTheme.typography.titleLarge)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
