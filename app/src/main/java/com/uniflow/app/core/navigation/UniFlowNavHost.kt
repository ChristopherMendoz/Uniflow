package com.uniflow.app.core.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import com.uniflow.app.feature.home.navigation.HomeRoute
import com.uniflow.app.feature.home.navigation.homeScreen

/**
 * Grafo de navegación raíz de UniFlow.
 *
 * Cada feature registra sus destinos con una extensión `NavGraphBuilder.<feature>Screen()`
 * declarada en `feature/<nombre>/navigation/` (convención en docs/ARCHITECTURE.md §7.1).
 * Este archivo solo compone esos registros; no conoce las pantallas ni sus ViewModels.
 *
 * El botón atrás del sistema lo gestiona [NavHost], y [rememberNavController] guarda la pila
 * en el estado restaurable, por lo que sobrevive a rotaciones y a la recreación de la actividad.
 */
@Composable
fun UniFlowNavHost(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
) {
    NavHost(
        navController = navController,
        // Destino inicial provisional: la pantalla de verificación, hasta que exista el flujo
        // real de inicio (onboarding #8 / dashboard).
        startDestination = HomeRoute,
        modifier = modifier,
    ) {
        homeScreen()
    }
}
