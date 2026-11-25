package com.uniflow.app.feature.curriculum.subject

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.component.EmptyState
import com.uniflow.app.core.designsystem.component.ErrorState
import com.uniflow.app.core.designsystem.component.LoadingState
import com.uniflow.app.core.designsystem.component.StateAction
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import com.uniflow.app.domain.model.RequirementKind
import com.uniflow.app.domain.usecase.curriculum.CurriculumSubjectDetail

@Composable
fun SubjectDetailScreen(onBack: () -> Unit, viewModel: SubjectDetailViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    SubjectDetailContent(state = state, onBack = onBack, onRetry = viewModel::retry)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubjectDetailContent(
    state: SubjectDetailUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.subject_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { innerPadding ->
        val contentModifier = Modifier.fillMaxSize().padding(innerPadding)
        when (state) {
            SubjectDetailUiState.Loading -> LoadingState(modifier = contentModifier)
            SubjectDetailUiState.Error -> ErrorState(
                title = stringResource(R.string.plan_error_title),
                message = stringResource(R.string.plan_error_message),
                onRetry = onRetry,
                modifier = contentModifier,
            )
            SubjectDetailUiState.NotFound -> EmptyState(
                title = stringResource(R.string.subject_not_found_title),
                message = stringResource(R.string.subject_not_found_message),
                action = StateAction(stringResource(R.string.action_back), onBack),
                modifier = contentModifier,
            )
            is SubjectDetailUiState.Content -> Detail(state.detail, contentModifier)
        }
    }
}

@Composable
private fun Detail(detail: CurriculumSubjectDetail, modifier: Modifier) {
    val spacing = UniFlowTheme.spacing
    val subject = detail.subject.subject
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(spacing.md),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            Text(subject.name, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
            Secondary(subject.code?.let { stringResource(R.string.subject_code, it) } ?: stringResource(R.string.subject_code_unknown))
            Secondary(
                detail.subject.effectiveCredits?.let { pluralStringResource(R.plurals.plan_credits, it, it) }
                    ?: stringResource(R.string.plan_credits_unknown),
            )
            Secondary(detail.period?.let { stringResource(R.string.subject_period, it.name) } ?: stringResource(R.string.subject_period_none))
            subject.description?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            detail.subject.placement.notes?.let { Secondary(stringResource(R.string.subject_notes, it)) }

            SectionTitle(stringResource(R.string.subject_requirements_title))
            if (detail.requirementAlternatives.isEmpty()) {
                Text(stringResource(R.string.subject_requirements_none), style = MaterialTheme.typography.bodyMedium)
            } else {
                if (detail.requirementAlternatives.size > 1) {
                    Text(stringResource(R.string.subject_requirements_any), style = MaterialTheme.typography.bodyMedium)
                }
                detail.requirementAlternatives.forEachIndexed { index, conditions ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                            if (detail.requirementAlternatives.size > 1) {
                                Text(stringResource(R.string.subject_requirement_option, index + 1), style = MaterialTheme.typography.labelLarge)
                            }
                            conditions.forEach { condition ->
                                Text(
                                    text = stringResource(
                                        when (condition.kind) {
                                            RequirementKind.PASSED -> R.string.subject_condition_passed
                                            RequirementKind.TAKEN -> R.string.subject_condition_taken
                                        },
                                        condition.requiredName,
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    }
                }
            }

            if (detail.equivalentNames.isNotEmpty()) {
                SectionTitle(stringResource(R.string.subject_equivalences_title))
                detail.equivalentNames.forEach { Text(stringResource(R.string.subject_equivalence, it), style = MaterialTheme.typography.bodyMedium) }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(top = UniFlowTheme.spacing.md).semantics { heading() },
    )
}

@Composable
private fun Secondary(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
