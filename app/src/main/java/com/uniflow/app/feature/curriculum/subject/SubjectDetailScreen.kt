package com.uniflow.app.feature.curriculum.subject

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.component.EmptyState
import com.uniflow.app.core.designsystem.component.ErrorState
import com.uniflow.app.core.designsystem.component.LoadingState
import com.uniflow.app.core.designsystem.component.PrimaryButton
import com.uniflow.app.core.designsystem.component.StateAction
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import com.uniflow.app.domain.model.RequirementKind
import com.uniflow.app.domain.usecase.curriculum.CurriculumSubjectDetail
import com.uniflow.app.feature.records.AttemptStatusLabel
import com.uniflow.app.feature.records.TransferredLabel
import com.uniflow.app.core.designsystem.component.SecondaryButton
import com.uniflow.app.core.designsystem.component.formatDate
import com.uniflow.app.core.designsystem.component.rememberDateFormatter

/** Navegación a los intentos de la asignatura ([attemptId] nulo = intento nuevo). */
typealias OpenAttempt = (programId: String, subjectId: String, attemptId: String?) -> Unit

@Composable
fun SubjectDetailScreen(
    onBack: () -> Unit,
    onOpenAttempt: OpenAttempt,
    onOpenTransfer: (programId: String, subjectId: String) -> Unit,
    viewModel: SubjectDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    SubjectDetailContent(state = state, onBack = onBack, onRetry = viewModel::retry, onOpenAttempt = onOpenAttempt, onOpenTransfer = onOpenTransfer)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubjectDetailContent(
    state: SubjectDetailUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenAttempt: OpenAttempt = { _, _, _ -> },
    onOpenTransfer: (programId: String, subjectId: String) -> Unit = { _, _ -> },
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
            is SubjectDetailUiState.Content -> Detail(state.detail, state.history, onOpenAttempt, onOpenTransfer, contentModifier)
        }
    }
}

@Composable
private fun Detail(
    detail: CurriculumSubjectDetail,
    history: SubjectHistoryUi,
    onOpenAttempt: OpenAttempt,
    onOpenTransfer: (programId: String, subjectId: String) -> Unit,
    modifier: Modifier,
) {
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
            Secondary(detail.period?.let { stringResource(R.string.subject_period, it.name) } ?: stringResource(R.string.subject_period_none))
            subject.description?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            detail.subject.placement.notes?.let { Secondary(stringResource(R.string.subject_notes, it)) }

            HistorySection(history, { attemptId -> onOpenAttempt(detail.programId, subject.id, attemptId) }) { onOpenTransfer(detail.programId, subject.id) }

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
                                            RequirementKind.CONCURRENT -> R.string.subject_condition_concurrent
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

/** Estado consolidado, acción de registrar y los intentos del primero al último. */
@Composable
private fun HistorySection(history: SubjectHistoryUi, onOpenAttempt: (attemptId: String?) -> Unit, onOpenTransfer: () -> Unit) {
    val spacing = UniFlowTheme.spacing
    SectionTitle(stringResource(R.string.subject_history_title))
    val status = history.currentStatus
    if (history.transfer != null) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
            Text(stringResource(R.string.subject_history_current), style = MaterialTheme.typography.bodyMedium)
            TransferredLabel()
        }
    } else if (status == null) {
        Text(stringResource(R.string.subject_history_pending), style = MaterialTheme.typography.bodyMedium)
    } else {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
            Text(stringResource(R.string.subject_history_current), style = MaterialTheme.typography.bodyMedium)
            AttemptStatusLabel(status)
        }
    }

    val block = history.registerBlock
    PrimaryButton(
        text = stringResource(R.string.subject_history_register),
        onClick = { onOpenAttempt(null) },
        enabled = block == null,
        modifier = Modifier.fillMaxWidth(),
    )
    // Una acción deshabilitada explica por qué (DESIGN_SYSTEM §7.1).
    block?.let {
        Secondary(
            stringResource(
                when (it) {
                    RegisterBlock.IN_PROGRESS -> R.string.subject_history_blocked_in_progress
                    RegisterBlock.APPROVED -> R.string.subject_history_blocked_approved
                    RegisterBlock.TRANSFERRED -> R.string.subject_history_blocked_transferred
                },
            ),
        )
    }

    if (history.canTransfer) {
        SecondaryButton(text = stringResource(R.string.transfer_register), onClick = onOpenTransfer, modifier = Modifier.fillMaxWidth())
    }
    history.transfer?.let { transfer ->
        val formatter = rememberDateFormatter()
        Card(onClick = onOpenTransfer, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                Text(stringResource(R.string.transfer_card_title), style = MaterialTheme.typography.titleSmall)
                Secondary(stringResource(R.string.transfer_card_institution, transfer.institution))
                transfer.sourceSubjectName?.let { Secondary(stringResource(R.string.transfer_card_subject, it)) }
                transfer.resolutionDate?.let { Secondary(stringResource(R.string.transfer_card_date, formatter.formatDate(it))) }
            }
        }
    }

    history.attempts.forEach { attempt ->
        Card(onClick = { onOpenAttempt(attempt.attemptId) }, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                Text(stringResource(R.string.subject_history_attempt, attempt.attemptNumber), style = MaterialTheme.typography.titleSmall)
                AttemptStatusLabel(attempt.status)
                Secondary(attempt.periodName?.let { stringResource(R.string.subject_history_period, it) } ?: stringResource(R.string.subject_history_no_period))
                attempt.electiveChoice?.let { Secondary(stringResource(R.string.subject_attempt_elective, it)) }
                attempt.notes?.let { Secondary(it) }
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
