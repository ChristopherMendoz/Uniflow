package com.uniflow.app.feature.planning.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.uniflow.app.feature.planning.PlanningScreen
import kotlinx.serialization.Serializable

/** Planificación de asignaturas en los períodos futuros del programa actual. */
@Serializable
data object PlanningRoute

fun NavController.navigateToPlanning() = navigate(PlanningRoute)

fun NavGraphBuilder.planningScreen(onBack: () -> Unit, onOpenPeriods: () -> Unit) {
    composable<PlanningRoute> {
        PlanningScreen(onBack = onBack, onOpenPeriods = onOpenPeriods)
    }
}
