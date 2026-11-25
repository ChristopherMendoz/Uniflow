package com.uniflow.app.feature.periods.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.uniflow.app.feature.periods.form.AcademicPeriodFormScreen
import com.uniflow.app.feature.periods.list.AcademicPeriodListScreen
import kotlinx.serialization.Serializable

/** Períodos académicos reales del programa actual. */
@Serializable
data object AcademicPeriodListRoute

/** Formulario de período del programa [programId]: nuevo si [periodId] es nulo. */
@Serializable
data class AcademicPeriodFormRoute(val programId: String, val periodId: String? = null) {
    companion object {
        /** Nombres de los argumentos en `SavedStateHandle`; deben coincidir con las propiedades. */
        const val ARG_PROGRAM_ID = "programId"
        const val ARG_PERIOD_ID = "periodId"
    }
}

fun NavController.navigateToAcademicPeriods() = navigate(AcademicPeriodListRoute)

fun NavController.navigateToAcademicPeriodForm(programId: String, periodId: String? = null) =
    navigate(AcademicPeriodFormRoute(programId, periodId))

fun NavGraphBuilder.academicPeriodScreens(
    onBack: () -> Unit,
    onOpenForm: (programId: String, periodId: String?) -> Unit,
) {
    composable<AcademicPeriodListRoute> {
        AcademicPeriodListScreen(
            onBack = onBack,
            onAddPeriod = { programId -> onOpenForm(programId, null) },
            onOpenPeriod = onOpenForm,
        )
    }
    composable<AcademicPeriodFormRoute> {
        AcademicPeriodFormScreen(onClose = onBack)
    }
}
