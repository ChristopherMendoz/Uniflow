package com.uniflow.app.feature.curriculum.catalog

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.component.ErrorState
import com.uniflow.app.core.designsystem.component.LoadingState
import com.uniflow.app.core.designsystem.component.PrimaryButton
import com.uniflow.app.core.designsystem.component.SecondaryButton
import com.uniflow.app.core.designsystem.theme.UniFlowTheme

/**
 * Elegir el pensum del programa en el catálogo (#22): país, universidad, facultad, carrera y
 * versión, con búsqueda en cada paso. Atrás vuelve al paso anterior; desde el primero, al plan.
 */
@Composable
fun CatalogPickerScreen(onClose: () -> Unit, viewModel: CatalogPickerViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val actions by viewModel.actions.collectAsStateWithLifecycle()
    val preview by viewModel.preview.collectAsStateWithLifecycle()
    val currentOnClose by rememberUpdatedState(onClose)
    LaunchedEffect(actions.adopted) {
        if (actions.adopted) currentOnClose()
    }
    val back = { if (!viewModel.onBack()) onClose() }
    BackHandler(onBack = back)
    preview?.let { reviewing ->
        CatalogPreviewContent(
            state = reviewing,
            actions = actions,
            onBack = viewModel::onCloseReview,
            onUse = viewModel::onUseReviewed,
            onRetry = viewModel::retry,
            onConfirm = viewModel::onConfirm,
            onDismissConfirm = viewModel::onDismissConfirm,
        )
        return
    }
    CatalogPickerContent(
        state = state,
        actions = actions,
        onBack = back,
        onClose = onClose,
        onQueryChange = viewModel::onQueryChange,
        onSelect = viewModel::onSelect,
        onReview = viewModel::onReview,
        onRetry = viewModel::retry,
        onConfirm = viewModel::onConfirm,
        onDismissConfirm = viewModel::onDismissConfirm,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogPickerContent(
    state: CatalogPickerUiState,
    actions: CatalogActionState,
    onBack: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onQueryChange: (String) -> Unit = {},
    onSelect: (CatalogOptionUi) -> Unit = {},
    onReview: (CatalogOptionUi) -> Unit = {},
    onRetry: () -> Unit = {},
    onConfirm: () -> Unit = {},
    onDismissConfirm: () -> Unit = {},
) {
    val spacing = UniFlowTheme.spacing
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.catalog_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { innerPadding ->
        val content = Modifier.fillMaxSize().padding(innerPadding)
        when (state) {
            CatalogPickerUiState.Loading -> LoadingState(content, stringResource(R.string.catalog_loading))
            CatalogPickerUiState.Error -> ErrorState(stringResource(R.string.catalog_error), stringResource(R.string.catalog_not_found_hint), content, onRetry = onRetry)
            is CatalogPickerUiState.Content -> Column(content, horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth()) {
                    StepHeader(state, actions, onQueryChange)
                    LazyColumn(Modifier.weight(1f)) {
                        items(state.options, key = { it.id ?: ALL }) { option ->
                            OptionRow(state.step, option, enabled = !actions.isAdopting, onReview = { onReview(option) }) { onSelect(option) }
                            HorizontalDivider()
                        }
                        item(key = FOOTER) { NotFound(state, onClose) }
                    }
                }
            }
        }
    }
    actions.pending?.let { pending -> ConfirmDialog(pending, actions.isAdopting, onConfirm, onDismissConfirm) }
}

@Composable
private fun StepHeader(state: CatalogPickerUiState.Content, actions: CatalogActionState, onQueryChange: (String) -> Unit) {
    val spacing = UniFlowTheme.spacing
    Column(Modifier.padding(horizontal = spacing.md, vertical = spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        if (state.path.isNotEmpty()) {
            Text(
                state.path.joinToString(" › ") { it.name },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            stringResource(stepTitle(state.step)),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        when {
            actions.adoptFailed -> Message(stringResource(R.string.catalog_adopt_failed), error = true)
            actions.withdrawn -> Message(stringResource(R.string.catalog_withdrawn), error = true)
        }
        if (state.hasOptions) {
            OutlinedTextField(
                value = state.query,
                onValueChange = onQueryChange,
                label = { Text(stringResource(R.string.catalog_search)) },
                singleLine = true,
                trailingIcon = if (state.query.isNotEmpty()) {
                    {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.catalog_clear_search))
                        }
                    }
                } else {
                    null
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        when {
            !state.hasOptions -> Message(stringResource(R.string.catalog_empty_step))
            state.options.none { it.id != null } -> Message(stringResource(R.string.catalog_no_results, state.query))
        }
    }
}

@Composable
private fun Message(text: String, error: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun OptionRow(step: CatalogStep, option: CatalogOptionUi, enabled: Boolean, onReview: () -> Unit, onClick: () -> Unit) {
    val name = if (option.id == null) stringResource(R.string.catalog_all_faculties) else option.name
    val detail = when {
        step != CatalogStep.VERSION -> option.detail
        option.detail != null -> stringResource(R.string.catalog_version_since, option.label.orEmpty(), option.detail)
        else -> stringResource(R.string.catalog_version, option.label.orEmpty())
    }
    if (step == CatalogStep.VERSION) {
        // Dos acciones: revisar (solo lectura) o usar el pensum.
        Column(Modifier.padding(horizontal = UniFlowTheme.spacing.md, vertical = UniFlowTheme.spacing.sm), verticalArrangement = Arrangement.spacedBy(UniFlowTheme.spacing.xs)) {
            Text(name, style = MaterialTheme.typography.titleMedium)
            detail?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Column(verticalArrangement = Arrangement.spacedBy(UniFlowTheme.spacing.xs)) {
                SecondaryButton(text = stringResource(R.string.catalog_review), onClick = onReview, enabled = enabled, modifier = Modifier.fillMaxWidth())
                PrimaryButton(text = stringResource(R.string.catalog_confirm), onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth())
            }
        }
        return
    }
    ListItem(
        headlineContent = { Text(name) },
        supportingContent = detail?.let { { Text(it) } },
        trailingContent = { Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null) },
        modifier = Modifier
            .heightIn(min = UniFlowTheme.spacing.minTouchTarget)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
    )
}

@Composable
private fun NotFound(state: CatalogPickerUiState.Content, onClose: () -> Unit) {
    val spacing = UniFlowTheme.spacing
    Column(Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        Text(stringResource(R.string.catalog_not_found_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SecondaryButton(text = stringResource(R.string.catalog_not_found), onClick = onClose, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
internal fun ConfirmDialog(pending: PendingAdoption, adopting: Boolean, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = { if (!adopting) onDismiss() },
        title = { Text(stringResource(R.string.catalog_confirm_title)) },
        text = { Text(stringResource(R.string.catalog_confirm_message, pending.curriculumName, pending.versionLabel)) },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !adopting) {
                Text(stringResource(if (adopting) R.string.catalog_adopting else R.string.catalog_confirm))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !adopting) { Text(stringResource(R.string.dialog_cancel)) } },
    )
}

private fun stepTitle(step: CatalogStep): Int = when (step) {
    CatalogStep.COUNTRY -> R.string.catalog_step_country
    CatalogStep.UNIVERSITY -> R.string.catalog_step_university
    CatalogStep.FACULTY -> R.string.catalog_step_faculty
    CatalogStep.PROGRAM -> R.string.catalog_step_program
    CatalogStep.VERSION -> R.string.catalog_step_version
}

private const val ALL = "__todas"
private const val FOOTER = "__pie"

@Preview(showBackground = true)
@Composable
private fun CatalogPickerPreview() {
    UniFlowTheme {
        CatalogPickerContent(
            state = CatalogPickerUiState.Content(
                step = CatalogStep.VERSION,
                path = listOf(CatalogChoice("xx", "País de prueba"), CatalogChoice("u", "Universidad de Prueba"), CatalogChoice("p", "Ingeniería de Prueba")),
                query = "",
                options = listOf(CatalogOptionUi("v1", "Plan de Prueba", "2015", "2015")),
                hasOptions = true,
            ),
            actions = CatalogActionState(),
            onBack = {},
            onClose = {},
        )
    }
}
