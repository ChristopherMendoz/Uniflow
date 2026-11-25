package com.uniflow.app.feature.programs.picker

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.component.EmptyState
import com.uniflow.app.core.designsystem.component.ErrorState
import com.uniflow.app.core.designsystem.component.LoadingState
import com.uniflow.app.core.designsystem.component.StateAction
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import com.uniflow.app.feature.programs.ProgramSummary

@Composable
fun ActiveProgramPickerScreen(
    onClose: () -> Unit,
    onAddProgram: () -> Unit,
    viewModel: ActiveProgramPickerViewModel = hiltViewModel(),
) {
    val content by viewModel.content.collectAsStateWithLifecycle()
    val actionState by viewModel.actionState.collectAsStateWithLifecycle()
    val currentOnClose by rememberUpdatedState(onClose)
    LaunchedEffect(actionState.done) {
        if (actionState.done) currentOnClose()
    }
    ActiveProgramPickerContent(
        content = content,
        actionState = actionState,
        onClose = onClose,
        onSelect = viewModel::select,
        onAddProgram = onAddProgram,
        onRetry = viewModel::retry,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActiveProgramPickerContent(
    content: PickerContent,
    actionState: PickerActionState,
    onClose: () -> Unit,
    onSelect: (String) -> Unit,
    onAddProgram: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = UniFlowTheme.spacing
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.picker_title)) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { innerPadding ->
        val contentModifier = Modifier.fillMaxSize().padding(innerPadding)
        when (content) {
            PickerContent.Loading -> LoadingState(modifier = contentModifier, message = stringResource(R.string.programs_loading))
            PickerContent.Error -> ErrorState(
                title = stringResource(R.string.programs_error_title),
                message = stringResource(R.string.programs_error_message),
                onRetry = onRetry,
                modifier = contentModifier,
            )
            is PickerContent.Loaded -> if (content.programs.isEmpty()) {
                EmptyState(
                    title = stringResource(R.string.programs_empty_active_title),
                    message = stringResource(R.string.programs_empty_active_message),
                    action = StateAction(stringResource(R.string.programs_add), onAddProgram),
                    modifier = contentModifier,
                )
            } else {
                LazyColumn(
                    modifier = contentModifier.selectableGroup(),
                    contentPadding = PaddingValues(spacing.md),
                    verticalArrangement = Arrangement.spacedBy(spacing.sm),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (actionState.selectFailed) {
                        item {
                            Text(
                                text = stringResource(R.string.picker_select_failed),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            )
                        }
                    }
                    items(content.programs, key = { it.id }) { program ->
                        val selected = program.id == content.currentId
                        val currentLabel = stringResource(R.string.picker_current)
                        Card(
                            modifier = Modifier
                                .widthIn(max = spacing.maxContentWidth)
                                .fillMaxWidth()
                                .selectable(
                                    selected = selected,
                                    enabled = !actionState.isSelecting,
                                    role = Role.RadioButton,
                                    onClick = { if (!selected) onSelect(program.id) else onClose() },
                                )
                                .semantics { if (selected) stateDescription = currentLabel },
                        ) {
                            Row(
                                modifier = Modifier.padding(spacing.md),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                            ) {
                                RadioButton(selected = selected, onClick = null)
                                Column(Modifier.weight(1f)) {
                                    ProgramSummary(program)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
