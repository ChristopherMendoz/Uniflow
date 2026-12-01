package com.uniflow.app.feature.eligibility

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.annotation.PluralsRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.VerticalDivider
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.uniflow.app.core.designsystem.component.IconCircle
import com.uniflow.app.core.designsystem.component.actionGradient
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.component.EmptyState
import com.uniflow.app.core.designsystem.component.ErrorState
import com.uniflow.app.core.designsystem.component.LoadingState
import com.uniflow.app.core.designsystem.component.StateAction
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import com.uniflow.app.domain.academicengine.Eligibility
import com.uniflow.app.domain.model.AttemptStatus
import com.uniflow.app.domain.model.RequirementKind
import com.uniflow.app.feature.periods.termOfYearLabel
import com.uniflow.app.feature.records.AttemptStatusLabel
import com.uniflow.app.feature.records.TransferredLabel
import com.uniflow.app.feature.records.labelRes

/* Presentación de la elegibilidad (DESIGN_SYSTEM §3.2): texto e icono, nunca solo color. */

@get:StringRes
val Eligibility.labelRes: Int
    get() = when (this) {
        Eligibility.AVAILABLE -> R.string.eligibility_available
        Eligibility.BLOCKED -> R.string.eligibility_blocked
        Eligibility.IN_PROGRESS -> R.string.attempt_status_in_progress
        Eligibility.APPROVED -> R.string.attempt_status_passed
    }

@get:StringRes
private val Eligibility.tabRes: Int
    get() = when (this) {
        Eligibility.AVAILABLE -> R.string.eligibility_tab_available
        Eligibility.BLOCKED -> R.string.eligibility_tab_blocked
        Eligibility.IN_PROGRESS -> R.string.eligibility_tab_in_progress
        Eligibility.APPROVED -> R.string.eligibility_tab_approved
    }

@get:DrawableRes
private val Eligibility.iconRes: Int
    get() = when (this) {
        Eligibility.AVAILABLE -> R.drawable.ic_lock_open
        Eligibility.BLOCKED -> R.drawable.ic_lock
        Eligibility.IN_PROGRESS -> R.drawable.ic_schedule
        Eligibility.APPROVED -> R.drawable.ic_check
    }

/** Color del texto de la etiqueta, con contraste de texto; los mismos tonos que [accent]. Bloqueada no es un error. */
@Composable
private fun Eligibility.color(): Color = when (this) {
    Eligibility.AVAILABLE -> UniFlowTheme.semantic.successText
    Eligibility.BLOCKED -> MaterialTheme.colorScheme.tertiary
    Eligibility.IN_PROGRESS -> MaterialTheme.colorScheme.primary
    Eligibility.APPROVED -> MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
fun EligibilityScreen(
    onBack: () -> Unit,
    onOpenSubject: (curriculumSubjectId: String) -> Unit,
    viewModel: EligibilityViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    EligibilityContent(
        state = state,
        onBack = onBack,
        onFilterChange = viewModel::onFilterChange,
        onOpenSubject = onOpenSubject,
        onRetry = viewModel::retry,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EligibilityContent(
    state: EligibilityUiState,
    onBack: () -> Unit,
    onFilterChange: (Eligibility) -> Unit,
    onOpenSubject: (String) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(R.string.eligibility_title), style = MaterialTheme.typography.titleLarge)
                        Text(
                            stringResource(R.string.eligibility_subtitle),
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
    ) { innerPadding ->
        val contentModifier = Modifier.fillMaxSize().padding(innerPadding)
        when (state) {
            EligibilityUiState.Loading -> LoadingState(modifier = contentModifier)
            EligibilityUiState.Error -> ErrorState(
                title = stringResource(R.string.plan_error_title),
                message = stringResource(R.string.eligibility_error),
                onRetry = onRetry,
                modifier = contentModifier,
            )
            EligibilityUiState.NoActiveProgram -> EmptyState(
                title = stringResource(R.string.plan_no_program_title),
                message = stringResource(R.string.plan_no_program_message),
                action = StateAction(stringResource(R.string.action_back), onBack),
                modifier = contentModifier,
            )
            EligibilityUiState.NoCurriculum -> EmptyState(
                title = stringResource(R.string.plan_no_curriculum_title),
                message = stringResource(R.string.eligibility_no_plan),
                action = StateAction(stringResource(R.string.action_back), onBack),
                modifier = contentModifier,
            )
            is EligibilityUiState.Content -> Column(contentModifier, horizontalAlignment = Alignment.CenterHorizontally) {
                val spacing = UniFlowTheme.spacing
                SummaryCard(state, Modifier.padding(horizontal = spacing.md, vertical = spacing.xs).widthIn(max = spacing.maxContentWidth).fillMaxWidth())
                FilterPills(state, onFilterChange)
                if (state.rows.isEmpty()) {
                    EmptyState(
                        title = stringResource(
                            when (state.filter) {
                                Eligibility.AVAILABLE -> R.string.eligibility_empty_available
                                Eligibility.BLOCKED -> R.string.eligibility_empty_blocked
                                Eligibility.IN_PROGRESS -> R.string.eligibility_empty_in_progress
                                Eligibility.APPROVED -> R.string.eligibility_empty_approved
                            },
                        ),
                        message = stringResource(R.string.eligibility_empty_message),
                    )
                } else {
                    EligibilityList(state, onOpenSubject)
                }
            }
        }
    }
}

/** Disponibles y bloqueadas, de un vistazo. */
@Composable
private fun SummaryCard(state: EligibilityUiState.Content, modifier: Modifier) {
    val spacing = UniFlowTheme.spacing
    Card(modifier, shape = MaterialTheme.shapes.large) {
        Row(Modifier.padding(spacing.md).height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
            SummaryStat(
                count = state.counts[Eligibility.AVAILABLE] ?: 0,
                label = R.plurals.eligibility_summary_available,
                icon = R.drawable.ic_lock_open,
                color = Eligibility.AVAILABLE.accent(),
                // El verde de iconos no llega a 4.5:1 como texto en el tema claro (#57).
                textColor = UniFlowTheme.semantic.successText,
                modifier = Modifier.weight(1f),
            )
            VerticalDivider(Modifier.padding(horizontal = spacing.sm))
            SummaryStat(
                count = state.counts[Eligibility.BLOCKED] ?: 0,
                label = R.plurals.eligibility_summary_blocked,
                icon = R.drawable.ic_lock,
                color = Eligibility.BLOCKED.accent(),
                textColor = Eligibility.BLOCKED.accent(),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SummaryStat(count: Int, @PluralsRes label: Int, @DrawableRes icon: Int, color: Color, textColor: Color, modifier: Modifier) {
    val text = pluralStringResource(label, count)
    val description = stringResource(R.string.eligibility_summary_description, count, text)
    Row(
        modifier.clearAndSetSemantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(UniFlowTheme.spacing.sm),
    ) {
        IconCircle(icon, containerColor = color.copy(alpha = 0.2f), contentColor = color, size = 40.dp)
        Column {
            Text(count.toString(), style = MaterialTheme.typography.headlineSmall, color = textColor)
            Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Filtros en forma de píldora, con su contador; el elegido con el degradado de acción. */
@Composable
private fun FilterPills(state: EligibilityUiState.Content, onFilterChange: (Eligibility) -> Unit) {
    val spacing = UniFlowTheme.spacing
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = spacing.md, vertical = spacing.xs)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
    ) {
        ELIGIBILITY_FILTERS.forEach { filter ->
            val selected = state.filter == filter
            val shape = CircleShape
            val color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
            Row(
                Modifier
                    .heightIn(min = spacing.minTouchTarget)
                    .then(
                        if (selected) {
                            Modifier.actionGradient(shape)
                        } else {
                            Modifier.clip(shape).border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                        },
                    )
                    .selectable(selected = selected, onClick = { onFilterChange(filter) }, role = Role.Tab)
                    .padding(horizontal = spacing.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            ) {
                Icon(painterResource(filter.iconRes), contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
                Text(stringResource(filter.tabRes, state.counts[filter] ?: 0), style = MaterialTheme.typography.labelLarge, color = color)
            }
        }
    }
}

@Composable
private fun EligibilityList(state: EligibilityUiState.Content, onOpenSubject: (String) -> Unit) {
    val spacing = UniFlowTheme.spacing
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = spacing.md, end = spacing.md, top = spacing.xs, bottom = spacing.xl),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        items(state.rows, key = { it.curriculumSubjectId }) { row ->
            EligibilityCard(row, { onOpenSubject(row.curriculumSubjectId) }, Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth())
        }
        item {
            Row(
                Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth().padding(top = spacing.xs),
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            ) {
                Icon(painterResource(R.drawable.ic_info), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                Text(
                    stringResource(R.string.eligibility_criterion),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Color de acento de cada estado en esta pantalla: disponible verde, bloqueada violeta, en curso azul, aprobada apagada. */
@Composable
fun Eligibility.accent(): Color = when (this) {
    Eligibility.AVAILABLE -> UniFlowTheme.semantic.success
    Eligibility.BLOCKED -> MaterialTheme.colorScheme.tertiary
    Eligibility.IN_PROGRESS -> MaterialTheme.colorScheme.primary
    Eligibility.APPROVED -> MaterialTheme.colorScheme.outline
}

/** Píldora con icono y texto del estado; TalkBack la lee como un solo texto. */
@Composable
private fun EligibilityPill(eligibility: Eligibility) {
    val label = stringResource(eligibility.labelRes)
    val accent = eligibility.accent()
    Row(
        Modifier
            .clip(CircleShape)
            .background(accent.copy(alpha = 0.2f))
            .padding(horizontal = UniFlowTheme.spacing.sm, vertical = UniFlowTheme.spacing.xxs)
            .clearAndSetSemantics { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(UniFlowTheme.spacing.xxs),
    ) {
        Icon(painterResource(eligibility.iconRes), contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun EligibilityCard(row: EligibilityRowUi, onClick: () -> Unit, modifier: Modifier) {
    val spacing = UniFlowTheme.spacing
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    val accent = row.eligibility.accent()
    Card(onClick = onClick, modifier = modifier, shape = MaterialTheme.shapes.large) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(5.dp).fillMaxHeight().background(accent))
            Row(Modifier.weight(1f).padding(spacing.sm), horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                IconCircle(R.drawable.ic_menu_book, containerColor = accent.copy(alpha = 0.2f), contentColor = accent, size = 40.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                        Text(row.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        if (row.transferred) TransferredLabel() else EligibilityPill(row.eligibility)
                    }
                    Text(
                        listOfNotNull(row.code, row.periodName ?: stringResource(R.string.plan_unplaced_section)).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = secondary,
                    )
                    if (row.offeredTerm != null && row.periodType != null &&
                        (row.eligibility == Eligibility.AVAILABLE || row.eligibility == Eligibility.BLOCKED)
                    ) {
                        Text(
                            stringResource(R.string.eligibility_offered_in, termOfYearLabel(row.periodType, row.offeredTerm)),
                            style = MaterialTheme.typography.bodySmall,
                            color = secondary,
                        )
                    }

                    // Repetirla: la reprobada o retirada queda disponible o bloqueada, pero se indica su último resultado.
                    row.ownStatus?.takeIf { row.eligibility == Eligibility.AVAILABLE || row.eligibility == Eligibility.BLOCKED }?.let { last ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                            Text(stringResource(R.string.eligibility_last_result), style = MaterialTheme.typography.bodySmall, color = secondary)
                            AttemptStatusLabel(last, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (row.viaEquivalence) {
                        Text(
                            stringResource(if (row.eligibility == Eligibility.APPROVED) R.string.eligibility_approved_by_equivalence else R.string.eligibility_met_by_equivalence),
                            style = MaterialTheme.typography.bodySmall,
                            color = secondary,
                        )
                    }
                    if (row.togetherWith.isNotEmpty()) {
                        Text(stringResource(R.string.eligibility_together, row.togetherWith.joinToString(", ")), style = MaterialTheme.typography.bodySmall)
                    }
                    if (row.missing.isNotEmpty()) {
                        // Lo que falta, en un recuadro del color de la tarjeta.
                        Row(
                            Modifier
                                .padding(top = spacing.xxs)
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .background(accent.copy(alpha = 0.12f))
                                .padding(spacing.sm),
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        ) {
                            Icon(painterResource(R.drawable.ic_info), contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                                Text(
                                    stringResource(if (row.alternativeCount > 1) R.string.eligibility_missing_closest else R.string.eligibility_missing),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                                row.missing.forEach { Text("• ${missingText(it)}", style = MaterialTheme.typography.bodyMedium) }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** "Aprobar Programación I (reprobada)", "Haber cursado Matemática (en curso: aún no cuenta)". */
@Composable
private fun missingText(condition: MissingConditionUi): String {
    val action = stringResource(
        when (condition.kind) {
            RequirementKind.PASSED -> R.string.eligibility_need_passed
            RequirementKind.TAKEN -> R.string.eligibility_need_taken
            RequirementKind.CONCURRENT -> R.string.eligibility_need_concurrent
        },
        condition.requiredName,
    )
    val status = when {
        condition.requiredInProgress -> stringResource(R.string.eligibility_required_in_progress)
        condition.requiredStatus == null -> stringResource(R.string.eligibility_required_never)
        else -> stringResource(condition.requiredStatus.labelRes).lowercase()
    }
    return stringResource(R.string.eligibility_need_with_status, action, status)
}

/** Icono y texto de la elegibilidad; TalkBack lo lee como un solo texto. */
@Composable
fun EligibilityLabel(eligibility: Eligibility) {
    val label = stringResource(eligibility.labelRes)
    val color = eligibility.color()
    Row(
        modifier = Modifier.clearAndSetSemantics { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(UniFlowTheme.spacing.xxs),
    ) {
        Icon(painterResource(eligibility.iconRes), contentDescription = null, tint = color, modifier = Modifier.size(UniFlowTheme.spacing.lg))
        Text(label, style = MaterialTheme.typography.labelLarge, color = color)
    }
}

@Preview(name = "Qué puedo cursar · claro", showBackground = true)
@Composable
private fun EligibilityLightPreview() {
    UniFlowTheme(darkTheme = false) {
        EligibilityContent(
            state = EligibilityUiState.Content(
                filter = Eligibility.BLOCKED,
                counts = mapOf(Eligibility.AVAILABLE to 4, Eligibility.BLOCKED to 1, Eligibility.IN_PROGRESS to 2, Eligibility.APPROVED to 9),
                rows = listOf(
                    EligibilityRowUi(
                        "c", "Programación II", "INF-102", "Semestre 2", Eligibility.BLOCKED, null,
                        missing = listOf(
                            MissingConditionUi(RequirementKind.PASSED, "Programación I", AttemptStatus.FAILED, false),
                            MissingConditionUi(RequirementKind.TAKEN, "Matemática I", AttemptStatus.IN_PROGRESS, true),
                        ),
                        alternativeCount = 1,
                    ),
                ),
            ),
            onBack = {}, onFilterChange = {}, onOpenSubject = {}, onRetry = {},
        )
    }
}
