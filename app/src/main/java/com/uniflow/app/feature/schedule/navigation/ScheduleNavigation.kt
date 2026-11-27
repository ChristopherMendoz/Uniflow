package com.uniflow.app.feature.schedule.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.uniflow.app.feature.schedule.ScheduleScreen
import com.uniflow.app.feature.schedule.form.ScheduleBlockFormScreen
import kotlinx.serialization.Serializable

/** Horario del programa actual. */
@Serializable
data object ScheduleRoute

/**
 * Bloque del horario del período [periodId] del programa [programId]; nuevo si [blockId] es nulo.
 * [day]: día propuesto para un bloque nuevo (1 = lunes … 7 = domingo).
 */
@Serializable
data class ScheduleBlockFormRoute(val programId: String, val periodId: String, val blockId: String? = null, val day: Int? = null) {
    companion object {
        /** Nombres de los argumentos en `SavedStateHandle`; deben coincidir con las propiedades. */
        const val ARG_PROGRAM_ID = "programId"
        const val ARG_PERIOD_ID = "periodId"
        const val ARG_BLOCK_ID = "blockId"
        const val ARG_DAY = "day"
    }
}

fun NavController.navigateToSchedule() = navigate(ScheduleRoute)

fun NavController.navigateToScheduleBlockForm(programId: String, periodId: String, blockId: String? = null, day: Int? = null) =
    navigate(ScheduleBlockFormRoute(programId, periodId, blockId, day))

fun NavGraphBuilder.scheduleScreens(
    onBack: () -> Unit,
    onOpenPeriods: () -> Unit,
    onOpenBlock: (programId: String, periodId: String, blockId: String?, day: Int?) -> Unit,
) {
    composable<ScheduleRoute> {
        ScheduleScreen(onBack = onBack, onOpenPeriods = onOpenPeriods, onOpenBlock = onOpenBlock)
    }
    composable<ScheduleBlockFormRoute> {
        ScheduleBlockFormScreen(onClose = onBack)
    }
}
