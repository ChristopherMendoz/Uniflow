package com.uniflow.app.feature.programs.list

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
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
                title = { Text(stringResource(R.string.programs_title)) },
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
                ExtendedFloatingActionButton(onClick = onAddProgram) {
                    Icon(painterResource(R.drawable.ic_add), contentDescription = null)
                    Spacer(Modifier.width(UniFlowTheme.spacing.sm))
                    Text(stringResource(R.string.programs_add))
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Column(Modifier.fillMaxSize().padding(innerPadding)) {
            PrimaryTabRow(selectedTabIndex = tabs.indexOfFirst { it.first == state.filter }) {
                tabs.forEach { (status, label) ->
                    Tab(
                        selected = state.filter == status,
                        onClick = { onFilterChange(status) },
                        text = { Text(stringResource(label)) },
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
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

@Composable
private fun ProgramList(
    programs: List<StudentProgram>,
    currentProgramId: String?,
    onOpenProgram: (String) -> Unit,
    onRestore: (String) -> Unit,
) {
    val spacing = UniFlowTheme.spacing
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        // Espacio inferior para que el botón flotante no tape la última tarjeta.
        contentPadding = PaddingValues(start = spacing.md, top = spacing.md, end = spacing.md, bottom = spacing.huge + spacing.huge),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        items(programs, key = { it.id }) { program ->
            ProgramCard(
                program = program,
                isCurrent = program.id == currentProgramId,
                onClick = { onOpenProgram(program.id) },
                onRestore = { onRestore(program.id) }.takeIf { program.status == ProgramStatus.ARCHIVED },
                modifier = Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ProgramCard(
    program: StudentProgram,
    isCurrent: Boolean,
    onClick: () -> Unit,
    onRestore: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val spacing = UniFlowTheme.spacing
    val semantic = UniFlowTheme.semantic
    Card(onClick = onClick, modifier = modifier) {
        Column(modifier = Modifier.padding(spacing.md)) {
            // Tarjeta de programa con la identidad de #4: icono, datos y, si es el actual, su marca con texto.
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                IconCircle(
                    R.drawable.ic_school,
                    containerColor = if (isCurrent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (isCurrent) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    size = 48.dp,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    ProgramSummary(program)
                    if (isCurrent) StatusPill(stringResource(R.string.picker_current), semantic.successContainer, semantic.onSuccessContainer)
                }
                if (isCurrent) Icon(painterResource(R.drawable.ic_check_circle), contentDescription = null, tint = semantic.success)
            }
            if (onRestore != null) {
                SecondaryButton(
                    text = stringResource(R.string.programs_restore),
                    onClick = onRestore,
                    modifier = Modifier.padding(top = spacing.sm),
                )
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
