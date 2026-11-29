package com.uniflow.app.feature.home.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptionsBuilder
import androidx.navigation.compose.composable
import com.uniflow.app.feature.home.HomeScreen
import kotlinx.serialization.Serializable

/** Ruta tipada de la pantalla de inicio. Sin argumentos. */
@Serializable
data object HomeRoute

fun NavController.navigateToHome(builder: NavOptionsBuilder.() -> Unit = {}) {
    navigate(HomeRoute, builder)
}

fun NavGraphBuilder.homeScreen(
    onOpenPrograms: () -> Unit,
    onChooseProgram: () -> Unit,
    onAddProgram: () -> Unit,
    onOpenPlan: () -> Unit,
    onOpenPeriods: () -> Unit,
    onOpenEligibility: () -> Unit,
    onOpenPlanning: () -> Unit,
    onOpenSchedule: () -> Unit,
    onOpenOrganization: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    composable<HomeRoute> {
        HomeScreen(onOpenPrograms = onOpenPrograms, onChooseProgram = onChooseProgram, onAddProgram = onAddProgram, onOpenPlan = onOpenPlan, onOpenPeriods = onOpenPeriods, onOpenEligibility = onOpenEligibility, onOpenPlanning = onOpenPlanning, onOpenSchedule = onOpenSchedule, onOpenOrganization = onOpenOrganization, onOpenSettings = onOpenSettings)
    }
}
