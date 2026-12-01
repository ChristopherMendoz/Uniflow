package com.uniflow.app.feature.planning

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.component.SecondaryButton
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import com.uniflow.app.domain.model.PeriodType
import com.uniflow.app.domain.usecase.planning.FinishPeriod
import com.uniflow.app.domain.usecase.planning.GraduationEstimate

/** Cuántas asignaturas inalcanzables se nombran antes de resumir el resto. */
private const val MAX_NAMED = 5

/** Estimación de graduación con sus supuestos (#36). Nunca se presenta como fecha oficial. */
@Composable
fun GraduationEstimateCard(estimate: GraduationEstimate, busy: Boolean, actions: PlanningActions, modifier: Modifier = Modifier) {
    val spacing = UniFlowTheme.spacing
    Card(modifier, shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            Text(stringResource(R.string.graduation_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            when (estimate) {
                GraduationEstimate.Complete -> Body(stringResource(R.string.graduation_complete))
                GraduationEstimate.NeedsMaxLoad -> {
                    Body(stringResource(R.string.graduation_needs_max_load))
                    SecondaryButton(stringResource(R.string.graduation_set_max_load), actions.onOpenMaxLoad, Modifier.fillMaxWidth(), enabled = !busy)
                }
                GraduationEstimate.NeedsReferencePeriod -> {
                    Body(stringResource(R.string.graduation_needs_reference))
                    SecondaryButton(stringResource(R.string.home_open_periods), actions.onOpenPeriods, Modifier.fillMaxWidth(), enabled = !busy)
                }
                is GraduationEstimate.Unreachable -> {
                    val names = estimate.subjectNames
                    val listed = names.take(MAX_NAMED).joinToString(", ") +
                        if (names.size > MAX_NAMED) " " + pluralStringResource(R.plurals.graduation_and_more, names.size - MAX_NAMED, names.size - MAX_NAMED) else ""
                    Body(stringResource(R.string.graduation_unreachable, listed))
                }
                is GraduationEstimate.Estimated -> Estimated(estimate)
            }
            Text(
                stringResource(R.string.graduation_disclaimer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Estimated(estimate: GraduationEstimate.Estimated) {
    val spacing = UniFlowTheme.spacing
    val finish = estimate.finish
    if (finish == FinishPeriod.Current) {
        Text(stringResource(R.string.graduation_finish_current), style = MaterialTheme.typography.bodyLarge)
    } else {
        Text(
            pluralStringResource(R.plurals.graduation_periods_remaining, estimate.periodsRemaining, estimate.periodsRemaining),
            style = MaterialTheme.typography.bodyLarge,
        )
        finishLabel(finish, estimate.periodType)?.let {
            Text(stringResource(R.string.graduation_finish_in, it), style = MaterialTheme.typography.bodyLarge)
        }
    }

    Text(stringResource(R.string.graduation_assumptions), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = spacing.xs))
    val assumptions = buildList {
        add(pluralStringResource(R.plurals.graduation_assume_load, estimate.maxLoad, estimate.maxLoad))
        add(stringResource(R.string.graduation_assume_first_try))
        if (estimate.inProgressAssumed > 0) {
            add(pluralStringResource(R.plurals.graduation_assume_in_progress, estimate.inProgressAssumed, estimate.inProgressAssumed))
        }
        if (estimate.plannedPeriodsUsed > 0) {
            add(pluralStringResource(R.plurals.graduation_assume_planned, estimate.plannedPeriodsUsed, estimate.plannedPeriodsUsed))
        }
        if (estimate.simulated.isNotEmpty()) {
            add(
                estimate.referencePeriodName?.let { stringResource(R.string.graduation_assume_regular_after, it) }
                    ?: stringResource(R.string.graduation_assume_regular),
            )
            add(stringResource(R.string.graduation_assume_rules))
        }
        if (finish is FinishPeriod.Simulated && finish.year == null && estimate.periodType.hasYears()) {
            add(stringResource(R.string.graduation_no_dates))
        }
    }
    assumptions.forEach { Body("• $it") }
    if (estimate.plannedWithWarnings) {
        Body("⚠ ${stringResource(R.string.graduation_planned_warnings)}")
    }

    if (estimate.simulated.isNotEmpty()) {
        var expanded by rememberSaveable { mutableStateOf(false) }
        TextButton(onClick = { expanded = !expanded }) {
            Text(stringResource(if (expanded) R.string.graduation_hide_simulated else R.string.graduation_show_simulated))
        }
        if (expanded) {
            estimate.simulated.forEachIndexed { index, period ->
                val label = finishLabel(FinishPeriod.Simulated(period.term, period.year), estimate.periodType)
                val title = label?.let { stringResource(R.string.graduation_simulated_title_with, index + 1, it) }
                    ?: stringResource(R.string.graduation_simulated_title, index + 1)
                Text(title, style = MaterialTheme.typography.labelLarge)
                Body(
                    if (period.subjectNames.isEmpty()) stringResource(R.string.graduation_simulated_empty) else period.subjectNames.joinToString(", "),
                )
            }
        }
    }
}

@Composable
private fun Body(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium)
}

/** Los tipos que avanzan con el calendario permiten calcular un año. */
private fun PeriodType?.hasYears(): Boolean =
    this == PeriodType.SEMESTER || this == PeriodType.QUADRIMESTER || this == PeriodType.TRIMESTER || this == PeriodType.YEAR

/** "2.º semestre de 2029", "2.º semestre", "2029", el nombre de un período planificado, o `null`. */
@Composable
private fun finishLabel(finish: FinishPeriod, type: PeriodType?): String? = when (finish) {
    FinishPeriod.Current -> null
    is FinishPeriod.Planned -> finish.name
    is FinishPeriod.Simulated -> {
        val term = finish.term?.let { t ->
            stringResource(
                when (type) {
                    PeriodType.QUADRIMESTER -> R.string.graduation_term_quadrimester
                    PeriodType.TRIMESTER -> R.string.graduation_term_trimester
                    else -> R.string.graduation_term_semester
                },
                t,
            )
        }
        when {
            term != null && finish.year != null -> stringResource(R.string.graduation_term_of_year, term, finish.year)
            term != null -> term
            finish.year != null -> finish.year.toString()
            else -> null
        }
    }
}
