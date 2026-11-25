package com.uniflow.app.feature.periods

import androidx.annotation.StringRes
import com.uniflow.app.R
import com.uniflow.app.domain.model.AcademicPeriodStatus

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
