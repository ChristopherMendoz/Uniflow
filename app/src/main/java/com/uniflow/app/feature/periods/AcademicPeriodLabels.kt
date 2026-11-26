package com.uniflow.app.feature.periods

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.uniflow.app.R
import com.uniflow.app.domain.model.AcademicPeriodStatus
import com.uniflow.app.domain.model.PeriodType

/* Etiquetas visibles de los estados. Las claves persistidas no dependen de ellas. */

@get:StringRes
val AcademicPeriodStatus.labelRes: Int
    get() = when (this) {
        AcademicPeriodStatus.PLANNED -> R.string.period_status_planned
        AcademicPeriodStatus.IN_PROGRESS -> R.string.period_status_in_progress
        AcademicPeriodStatus.CLOSED -> R.string.period_status_closed
    }

/** Título de la sección que agrupa los períodos con este estado. */
@get:StringRes
val AcademicPeriodStatus.sectionRes: Int
    get() = when (this) {
        AcademicPeriodStatus.PLANNED -> R.string.periods_section_planned
        AcademicPeriodStatus.IN_PROGRESS -> R.string.periods_section_in_progress
        AcademicPeriodStatus.CLOSED -> R.string.periods_section_closed
    }

/** Acción rápida de la lista: iniciar un planificado, cerrar uno en curso o reabrir uno cerrado. */
val AcademicPeriodStatus.quickTransition: AcademicPeriodStatus
    get() = when (this) {
        AcademicPeriodStatus.PLANNED -> AcademicPeriodStatus.IN_PROGRESS
        AcademicPeriodStatus.IN_PROGRESS -> AcademicPeriodStatus.CLOSED
        AcademicPeriodStatus.CLOSED -> AcademicPeriodStatus.IN_PROGRESS
    }

@get:StringRes
val AcademicPeriodStatus.quickActionRes: Int
    get() = when (this) {
        AcademicPeriodStatus.PLANNED -> R.string.periods_action_start
        AcademicPeriodStatus.IN_PROGRESS -> R.string.periods_action_close
        AcademicPeriodStatus.CLOSED -> R.string.periods_action_reopen
    }

/** "2.º semestre", "1.er cuatrimestre"... Solo para tipos con partes del año (OfferingRule). */
@Composable
fun termOfYearLabel(type: PeriodType, term: Int): String = stringResource(
    when (type) {
        PeriodType.QUADRIMESTER -> R.string.term_of_year_quadrimester
        PeriodType.TRIMESTER -> R.string.term_of_year_trimester
        else -> R.string.term_of_year_semester
    },
    term,
)
