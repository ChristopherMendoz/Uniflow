package com.uniflow.app.feature.curriculum.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.component.ErrorState
import com.uniflow.app.core.designsystem.component.LoadingState
import com.uniflow.app.core.designsystem.component.PrimaryButton
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import com.uniflow.app.domain.model.RequirementKind
import com.uniflow.app.domain.usecase.catalog.CatalogPreviewSection
import com.uniflow.app.domain.usecase.catalog.CatalogPreviewSubject

/**
 * Revisar un pensum del catálogo (#152): períodos, asignaturas y requisitos en solo lectura. No
 * guarda nada; «Usar este pensum» pide la misma confirmación que la lista de versiones.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogPreviewContent(
    state: CatalogPreviewUiState,
    actions: CatalogActionState,
    onBack: () -> Unit,
    onUse: () -> Unit,
    onRetry: () -> Unit,
    onConfirm: () -> Unit,
    onDismissConfirm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = UniFlowTheme.spacing
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.catalog_review_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
        bottomBar = {
            if (state is CatalogPreviewUiState.Content) {
                Surface(tonalElevation = 3.dp) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        PrimaryButton(
                            text = stringResource(R.string.catalog_confirm),
                            onClick = onUse,
                            enabled = !actions.isAdopting,
                            modifier = Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth().padding(spacing.md),
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        val content = Modifier.fillMaxSize().padding(innerPadding)
        when (state) {
            CatalogPreviewUiState.Loading -> LoadingState(content, stringResource(R.string.catalog_loading))
            CatalogPreviewUiState.Error -> ErrorState(stringResource(R.string.catalog_review_error), stringResource(R.string.catalog_review_error_hint), content, onRetry = onRetry)
            CatalogPreviewUiState.Unavailable -> ErrorState(stringResource(R.string.catalog_withdrawn), stringResource(R.string.catalog_review_error_hint), content, onRetry = onBack, retryLabel = stringResource(R.string.action_back))
            is CatalogPreviewUiState.Content -> Column(content, horizontalAlignment = Alignment.CenterHorizontally) {
                LazyColumn(
                    Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(spacing.sm),
                    contentPadding = PaddingValues(spacing.md),
                ) {
                    item(key = "header") {
                        Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                            Text(state.preview.curriculumName, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                            Text(
                                stringResource(R.string.catalog_version, state.preview.versionLabel),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(stringResource(R.string.catalog_review_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    state.preview.sections.forEachIndexed { index, section ->
                        item(key = "section-$index") { SectionHeader(section) }
                        itemsIndexed(section.subjects, key = { i, _ -> "subject-$index-$i" }) { _, subject -> SubjectCard(subject) }
                    }
                }
            }
        }
    }
    actions.pending?.let { pending -> ConfirmDialog(pending, actions.isAdopting, onConfirm, onDismissConfirm) }
}

@Composable
private fun SectionHeader(section: CatalogPreviewSection) {
    Text(
        text = section.periodName ?: stringResource(R.string.plan_unplaced_section),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(top = UniFlowTheme.spacing.sm).semantics { heading() },
    )
}

@Composable
private fun SubjectCard(subject: CatalogPreviewSubject) {
    val spacing = UniFlowTheme.spacing
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
            Text(subject.name, style = MaterialTheme.typography.titleSmall)
            subject.code?.let {
                Text(stringResource(R.string.subject_code, it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (subject.electiveOptions.isNotEmpty()) {
                Text(stringResource(R.string.catalog_review_elective, subject.electiveOptions.joinToString(" / ")), style = MaterialTheme.typography.bodySmall)
            }
            if (subject.requirementAlternatives.isEmpty()) {
                Text(stringResource(R.string.subject_requirements_none), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                val several = subject.requirementAlternatives.size > 1
                if (several) Text(stringResource(R.string.subject_requirements_any), style = MaterialTheme.typography.bodySmall)
                subject.requirementAlternatives.forEachIndexed { index, conditions ->
                    if (several) Text(stringResource(R.string.subject_requirement_option, index + 1), style = MaterialTheme.typography.labelMedium)
                    conditions.forEach { condition ->
                        Text(
                            stringResource(
                                when (condition.kind) {
                                    RequirementKind.PASSED -> R.string.subject_condition_passed
                                    RequirementKind.TAKEN -> R.string.subject_condition_taken
                                    RequirementKind.CONCURRENT -> R.string.subject_condition_concurrent
                                },
                                condition.requiredName,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}
