package com.uniflow.app.feature.curriculum.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.component.EmptyState
import kotlinx.serialization.Serializable

/** Panel de detalle sin asignatura elegida. */
@Serializable
private data object SubjectPaneEmptyRoute

/**
 * Panel de detalle de asignatura del Pensum en ventanas expandidas (#147).
 *
 * Reutiliza la ruta y el ViewModel del detalle con un `NavHost` **anidado**: cada asignatura es un
 * destino con sus argumentos, igual que a pantalla completa, y la pila se restaura al recrear la
 * actividad. [selectedId] manda: `null` muestra el estado vacío. [detail] dibuja el detalle de la
 * asignatura recibida; [onClose] la deselecciona.
 */
@Composable
fun SubjectDetailPane(
    selectedId: String?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    detail: @Composable (curriculumSubjectId: String, onClose: () -> Unit) -> Unit,
) {
    val navController = rememberNavController()
    LaunchedEffect(selectedId) {
        if (selectedId == null) {
            navController.popBackStack<SubjectPaneEmptyRoute>(inclusive = false)
        } else {
            navController.navigate(CurriculumSubjectRoute(selectedId)) {
                popUpTo<SubjectPaneEmptyRoute> { inclusive = false }
                launchSingleTop = true
            }
        }
    }
    // Atrás del sistema vuelve al estado vacío dentro del panel: la selección debe seguirlo, o no se
    // podría volver a elegir la misma asignatura.
    val entry by navController.currentBackStackEntryAsState()
    var showedDetail by remember { mutableStateOf(false) }
    LaunchedEffect(entry) {
        val current = entry ?: return@LaunchedEffect
        if (current.destination.hasRoute<SubjectPaneEmptyRoute>()) {
            if (showedDetail) {
                showedDetail = false
                if (selectedId != null) onClose()
            }
        } else {
            showedDetail = true
        }
    }
    NavHost(navController, startDestination = SubjectPaneEmptyRoute, modifier = modifier) {
        composable<SubjectPaneEmptyRoute> {
            EmptyState(
                title = stringResource(R.string.plan_pane_empty_title),
                message = stringResource(R.string.plan_pane_empty_message),
            )
        }
        composable<CurriculumSubjectRoute> { entry ->
            detail(entry.toRoute<CurriculumSubjectRoute>().curriculumSubjectId, onClose)
        }
    }
}
