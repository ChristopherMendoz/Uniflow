package com.uniflow.app.domain.usecase.dashboard

import com.uniflow.app.domain.model.AcademicPeriodStatus
import com.uniflow.app.domain.usecase.organization.ExamItem
import com.uniflow.app.domain.usecase.organization.ObserveOrganizationUseCase
import com.uniflow.app.domain.usecase.organization.OrganizationState
import com.uniflow.app.domain.usecase.organization.TaskItem
import com.uniflow.app.domain.usecase.schedule.ObserveScheduleUseCase
import com.uniflow.app.domain.usecase.schedule.ScheduleEntry
import com.uniflow.app.domain.usecase.schedule.ScheduleState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import java.time.LocalDate
import javax.inject.Inject

/*
 * Panel del programa actual en Inicio (#42, PROJECT_DEFINITION §7.10). Contenido decidido por el
 * usuario: clases de hoy, tareas próximas y exámenes próximos, junto al avance que ya existía.
 * Todo sale de datos reales del programa actual; no hay datos de ejemplo.
 */

data class Dashboard(
    val programId: String,
    val today: LocalDate,
    /** Período en curso cuyo horario se usa; `null` si no hay ninguno en curso. */
    val currentPeriodName: String?,
    /** Bloques de hoy del horario del período en curso, por hora. */
    val todayClasses: List<ScheduleEntry>,
    /** Todas las vencidas, de la más antigua a la más reciente. */
    val overdueTasks: List<TaskItem>,
    /** Las próximas [LIMIT] pendientes con fecha. */
    val upcomingTasks: List<TaskItem>,
    /** Pendientes con fecha que no caben en [upcomingTasks], más las que no tienen fecha. */
    val otherPendingTasks: Int,
    /** Los próximos [LIMIT] exámenes con fecha (de hoy en adelante). */
    val upcomingExams: List<ExamItem>,
) {
    companion object {
        const val LIMIT = 3
    }
}

sealed interface DashboardState {
    data object NoActiveProgram : DashboardState
    data class Ready(val dashboard: Dashboard) : DashboardState
}

/** Combina tareas, exámenes y horario del programa actual. «Hoy» es el de la organización (zona del dispositivo). */
class ObserveDashboardUseCase(private val source: () -> Flow<DashboardState>) {

    @Inject
    constructor(observeOrganization: ObserveOrganizationUseCase, observeSchedule: ObserveScheduleUseCase) : this({
        combine(observeOrganization(), observeSchedule(null)) { organization, schedule -> build(organization, schedule) }
    })

    operator fun invoke(): Flow<DashboardState> = source().distinctUntilChanged()

    companion object {
        /** Pura: agrupa el estado de la organización y del horario. */
        fun build(organization: OrganizationState, schedule: ScheduleState): DashboardState {
            val overview = (organization as? OrganizationState.Ready)?.overview ?: return DashboardState.NoActiveProgram
            // El horario por defecto es el del período en curso; si no hay ninguno en curso, no hay «clases de hoy».
            val current = (schedule as? ScheduleState.Ready)?.overview
                ?.takeIf { it.programId == overview.programId && it.period.status == AcademicPeriodStatus.IN_PROGRESS }
            val todayClasses = current?.entries.orEmpty().filter { it.block.dayOfWeek == overview.today.dayOfWeek }
            return DashboardState.Ready(
                Dashboard(
                    programId = overview.programId,
                    today = overview.today,
                    currentPeriodName = current?.period?.name,
                    todayClasses = todayClasses,
                    overdueTasks = overview.overdueTasks,
                    upcomingTasks = overview.upcomingTasks.take(Dashboard.LIMIT),
                    otherPendingTasks = (overview.upcomingTasks.size - Dashboard.LIMIT).coerceAtLeast(0) + overview.undatedTasks.size,
                    upcomingExams = overview.upcomingExams.take(Dashboard.LIMIT),
                ),
            )
        }
    }
}
