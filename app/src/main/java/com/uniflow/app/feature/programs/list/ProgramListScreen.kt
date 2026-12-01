package com.uniflow.app.feature.programs.list

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.uniflow.app.core.designsystem.component.ProgressRing
import com.uniflow.app.core.designsystem.component.actionGradient
import com.uniflow.app.core.designsystem.theme.BrandColors
import com.uniflow.app.domain.usecase.progress.ProgramProgress
import com.uniflow.app.core.designsystem.component.StatusPill
import com.uniflow.app.core.designsystem.component.IconCircle
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.component.EmptyState
import com.uniflow.app.core.designsystem.component.ErrorState
import com.uniflow.app.core.designsystem.component.LoadingState
import com.uniflow.app.core.designsystem.component.SecondaryButton
import com.uniflow.app.core.designsystem.component.StateAction
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import com.uniflow.app.domain.model.DayShift
import com.uniflow.app.domain.model.ProgramStatus
import com.uniflow.app.domain.model.StudentProgram
import com.uniflow.app.domain.model.StudyMode
import com.uniflow.app.feature.programs.ProgramSummary
import java.time.Instant
import java.time.LocalDate

@Composable
fun ProgramListScreen(
    onBack: () -> Unit,
    onAddProgram: () -> Unit,
    onOpenProgram: (String) -> Unit,
    viewModel: ProgramListViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val restoreFailed by viewModel.restoreFailed.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val restoreFailedMessage = stringResource(R.string.programs_restore_failed)
    LaunchedEffect(restoreFailed) {
        if (restoreFailed) {
            snackbarHostState.showSnackbar(restoreFailedMessage)
            viewModel.onRestoreFailureShown()
        }
    }
    ProgramListContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onFilterChange = viewModel::onFilterChange,
        onAddProgram = onAddProgram,
        onOpenProgram = onOpenProgram,
        onRestore = viewModel::restore,
        onRetry = viewModel::retry,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProgramListContent(
    state: ProgramListUiState,
    onBack: () -> Unit,
    onFilterChange: (ProgramStatus) -> Unit,
    onAddProgram: () -> Unit,
    onOpenProgram: (String) -> Unit,
    onRestore: (String) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val tabs = listOf(ProgramStatus.ACTIVE to R.string.programs_tab_active, ProgramStatus.ARCHIVED to R.string.programs_tab_archived)
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(R.string.programs_title), style = MaterialTheme.typography.titleLarge)
                        Text(
                            stringResource(R.string.programs_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
        floatingActionButton = {
            // Solo en Activos con programas: los nuevos siempre se crean activos, y con la lista
            // vacía la acción ya la ofrece el estado vacío (una sola acción primaria, DESIGN_SYSTEM §7.1).
            val hasPrograms = (state.content as? ProgramListContent.Loaded)?.programs?.isNotEmpty() == true
            if (state.filter == ProgramStatus.ACTIVE && hasPrograms) {
                // Variante con contenido explícito: la de `text`/`icon` no expone la etiqueta a TalkBack.
                ExtendedFloatingActionButton(
                    onClick = onAddProgram,
                    shape = CircleShape,
                    containerColor = BrandColors.ElectricBlue,
                    contentColor = Color.White,
                ) {
                    Icon(painterResource(R.drawable.ic_add), contentDescription = null)
                    Spacer(Modifier.width(UniFlowTheme.spacing.sm))
                    Text(stringResource(R.string.programs_add))
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Column(Modifier.fillMaxSize().padding(innerPadding)) {
            TabPills(tabs, state.filter, onFilterChange)
            when (val content = state.content) {
                ProgramListContent.Loading -> LoadingState(message = stringResource(R.string.programs_loading))
                ProgramListContent.Error -> ErrorState(
                    title = stringResource(R.string.programs_error_title),
                    message = stringResource(R.string.programs_error_message),
                    onRetry = onRetry,
                )
                is ProgramListContent.Loaded -> if (content.programs.isEmpty()) {
                    EmptyPrograms(filter = state.filter, onAddProgram = onAddProgram)
                } else {
                    ProgramList(
                        currentProgramId = state.currentProgramId,
                        programs = content.programs,
                        progress = state.progress,
                        onOpenProgram = onOpenProgram,
                        onRestore = onRestore,
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyPrograms(filter: ProgramStatus, onAddProgram: () -> Unit) {
    when (filter) {
        ProgramStatus.ACTIVE -> EmptyState(
            title = stringResource(R.string.programs_empty_active_title),
            message = stringResource(R.string.programs_empty_active_message),
            action = StateAction(stringResource(R.string.programs_add), onAddProgram),
        )
        ProgramStatus.ARCHIVED -> EmptyState(
            title = stringResource(R.string.programs_empty_archived_title),
            message = stringResource(R.string.programs_empty_archived_message),
        )
    }
}

/** Pestañas en forma de píldora: la elegida con el degradado de acción. */
@Composable
private fun TabPills(tabs: List<Pair<ProgramStatus, Int>>, selected: ProgramStatus, onFilterChange: (ProgramStatus) -> Unit) {
    val spacing = UniFlowTheme.spacing
    val shape = CircleShape
    Box(Modifier.fillMaxWidth().padding(horizontal = spacing.md, vertical = spacing.xs), contentAlignment = Alignment.Center) {
        Row(
            Modifier
                .widthIn(max = spacing.maxContentWidth)
                .fillMaxWidth()
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(spacing.xxs)
                .selectableGroup(),
        ) {
            tabs.forEach { (status, label) ->
                val isSelected = status == selected
                Box(
                    Modifier
                        .weight(1f)
                        .heightIn(min = spacing.minTouchTarget)
                        .then(if (isSelected) Modifier.actionGradient(shape) else Modifier.clip(shape))
                        .selectable(selected = isSelected, onClick = { onFilterChange(status) }, role = Role.Tab),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(label),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun ProgramList(
    programs: List<StudentProgram>,
    currentProgramId: String?,
    progress: Map<String, ProgramProgress>,
    onOpenProgram: (String) -> Unit,
    onRestore: (String) -> Unit,
) {
    val spacing = UniFlowTheme.spacing
    val itemModifier = Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth()
    // El programa actual va destacado arriba; el resto, debajo.
    val current = programs.firstOrNull { it.id == currentProgramId && it.status == ProgramStatus.ACTIVE }
    val others = programs.filter { it.id != current?.id }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        // Espacio inferior para que el botón flotante no tape la última tarjeta.
        contentPadding = PaddingValues(start = spacing.md, top = spacing.xs, end = spacing.md, bottom = spacing.huge + spacing.huge),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (current != null) {
            item(key = current.id) {
                CurrentProgramCard(current, progress[current.id], onClick = { onOpenProgram(current.id) }, modifier = itemModifier)
            }
            if (others.isNotEmpty()) {
                item(key = "otros") {
                    Text(
                        stringResource(R.string.programs_others),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = itemModifier.padding(top = spacing.sm).semantics { heading() },
                    )
                }
            }
        }
        items(others, key = { it.id }) { program ->
            ProgramCard(
                program = program,
                progress = progress[program.id],
                onClick = { onOpenProgram(program.id) },
                onRestore = { onRestore(program.id) }.takeIf { program.status == ProgramStatus.ARCHIVED },
                modifier = itemModifier,
            )
        }
    }
}

@Composable
private fun progressDescription(progress: ProgramProgress): String =
    stringResource(R.string.programs_progress_description, progress.percent, progress.approved, progress.totalSubjects)

/** El programa actual: datos, marca y su avance con anillo y cifras. */
@Composable
private fun CurrentProgramCard(program: StudentProgram, progress: ProgramProgress?, onClick: () -> Unit, modifier: Modifier) {
    val spacing = UniFlowTheme.spacing
    val semantic = UniFlowTheme.semantic
    Card(onClick = onClick, modifier = modifier, shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                IconCircle(R.drawable.ic_school, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer, size = 52.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    ProgramSummary(program)
                    StatusPill(stringResource(R.string.programs_current), semantic.successContainer, semantic.onSuccessContainer)
                }
            }
            if (progress == null || progress.isEmpty) {
                Text(stringResource(R.string.programs_no_curriculum), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.lg)) {
                    ProgressRing(
                        fraction = progress.fraction,
                        description = progressDescription(progress),
                        size = 112.dp,
                        strokeWidth = 11.dp,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    ) {
                        Text(stringResource(R.string.programs_percent, progress.percent), style = MaterialTheme.typography.headlineSmall)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        Stat(R.drawable.ic_check_circle, semantic.success, stringResource(R.string.programs_approved_of, progress.approved, progress.totalSubjects), stringResource(R.string.programs_approved_label))
                        if (progress.inProgress > 0) {
                            Stat(R.drawable.ic_schedule, MaterialTheme.colorScheme.primary, stringResource(R.string.programs_in_progress, progress.inProgress), null)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Stat(@DrawableRes icon: Int, color: Color, value: String, label: String?) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(UniFlowTheme.spacing.xs)) {
        Icon(painterResource(icon), contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
        Column {
            Text(value, style = MaterialTheme.typography.titleMedium)
            label?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

@Composable
private fun ProgramCard(
    program: StudentProgram,
    progress: ProgramProgress?,
    onClick: () -> Unit,
    onRestore: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val spacing = UniFlowTheme.spacing
    Card(onClick = onClick, modifier = modifier, shape = MaterialTheme.shapes.large) {
        Column(modifier = Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                IconCircle(R.drawable.ic_school, MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer, size = 48.dp)
                ProgramSummary(program, Modifier.weight(1f))
                if (progress != null && !progress.isEmpty) {
                    ProgressRing(
                        fraction = progress.fraction,
                        description = progressDescription(progress),
                        size = 64.dp,
                        strokeWidth = 6.dp,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        progressColors = listOf(MaterialTheme.colorScheme.tertiary, MaterialTheme.colorScheme.tertiary),
                    ) {
                        Text(stringResource(R.string.programs_percent, progress.percent), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            if (progress != null && !progress.isEmpty) {
                HorizontalDivider()
                Text(
                    "${stringResource(R.string.programs_approved_of, progress.approved, progress.totalSubjects)} ${stringResource(R.string.programs_approved_label)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clearAndSetSemantics { },
                )
            }
            if (onRestore != null) {
                SecondaryButton(text = stringResource(R.string.programs_restore), onClick = onRestore)
            }
        }
    }
}

private val previewPrograms = listOf(
    StudentProgram(
        id = "1", studentId = "p", customProgramName = "Ingeniería en Sistemas", studyMode = StudyMode.DAY,
        dayShift = DayShift.MORNING, status = ProgramStatus.ACTIVE, startDate = LocalDate.of(2024, 3, 1),
        expectedEndDate = LocalDate.of(2028, 12, 15), createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH,
    ),
    StudentProgram(
        id = "2", studentId = "p", customProgramName = "Administración de Empresas", studyMode = StudyMode.SATURDAY,
        status = ProgramStatus.ACTIVE, startDate = null, expectedEndDate = null, createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH,
    ),
)

@Preview(name = "Programas · claro", showBackground = true)
@Composable
private fun ProgramListLightPreview() {
    UniFlowTheme(darkTheme = false) {
        ProgramListContent(
            state = ProgramListUiState(content = ProgramListContent.Loaded(previewPrograms)),
            onBack = {}, onFilterChange = {}, onAddProgram = {}, onOpenProgram = {}, onRestore = {}, onRetry = {},
        )
    }
}

@Preview(name = "Programas · oscuro · vacío", showBackground = true)
@Composable
private fun ProgramListDarkEmptyPreview() {
    UniFlowTheme(darkTheme = true) {
        ProgramListContent(
            state = ProgramListUiState(content = ProgramListContent.Loaded(emptyList())),
            onBack = {}, onFilterChange = {}, onAddProgram = {}, onOpenProgram = {}, onRestore = {}, onRetry = {},
        )
    }
}
