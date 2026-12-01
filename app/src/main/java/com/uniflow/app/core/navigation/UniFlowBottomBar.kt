package com.uniflow.app.core.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import com.uniflow.app.core.designsystem.adaptive.currentWindowWidthClass
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import com.uniflow.app.R
import com.uniflow.app.feature.curriculum.navigation.CurriculumPlanRoute
import com.uniflow.app.feature.home.navigation.HomeRoute
import com.uniflow.app.feature.more.navigation.MoreRoute
import com.uniflow.app.feature.planning.navigation.PlanningRoute
import kotlin.reflect.KClass

/** Destinos de la barra inferior (#4, decisión del usuario): Inicio · Pensum · Planificación · Más. */
enum class TopLevelDestination(val route: Any, val routeClass: KClass<*>, @DrawableRes val icon: Int, @StringRes val label: Int) {
    HOME(HomeRoute, HomeRoute::class, R.drawable.ic_home, R.string.nav_home),
    PLAN(CurriculumPlanRoute, CurriculumPlanRoute::class, R.drawable.ic_school, R.string.nav_plan),
    PLANNING(PlanningRoute, PlanningRoute::class, R.drawable.ic_calendar_month, R.string.nav_planning),
    MORE(MoreRoute, MoreRoute::class, R.drawable.ic_menu, R.string.nav_more),
    ;

    fun isSelected(destination: NavDestination?): Boolean = destination?.hierarchy?.any { it.hasRoute(routeClass) } == true

    companion object {
        /** La barra solo se muestra en estos destinos; los formularios y detalles ocupan toda la pantalla. */
        fun of(destination: NavDestination?): TopLevelDestination? = entries.firstOrNull { it.isSelected(destination) }
    }
}

@Composable
fun UniFlowBottomBar(current: NavDestination?, onSelect: (TopLevelDestination) -> Unit, modifier: Modifier = Modifier) {
    NavigationBar(modifier = modifier.testTag(BOTTOM_BAR_TAG)) {
        TopLevelDestination.entries.forEach { destination ->
            NavigationBarItem(
                selected = destination.isSelected(current),
                onClick = { onSelect(destination) },
                icon = { Icon(painterResource(destination.icon), contentDescription = null) },
                label = { Text(stringResource(destination.label), style = MaterialTheme.typography.labelMedium) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                ),
            )
        }
    }
}

/**
 * Los mismos destinos en un riel lateral (#145): se usa cuando la ventana no es compacta (tabletas,
 * plegables abiertos y teléfonos en horizontal), donde una barra inferior ancha desperdicia espacio.
 */
@Composable
fun UniFlowNavigationRail(current: NavDestination?, onSelect: (TopLevelDestination) -> Unit, modifier: Modifier = Modifier) {
    NavigationRail(modifier = modifier.testTag(NAVIGATION_RAIL_TAG), containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        // Los destinos se centran en vertical, como pide Material 3 para el riel sin acción principal.
        Spacer(Modifier.weight(1f))
        TopLevelDestination.entries.forEach { destination ->
            NavigationRailItem(
                selected = destination.isSelected(current),
                onClick = { onSelect(destination) },
                icon = { Icon(painterResource(destination.icon), contentDescription = null) },
                label = { Text(stringResource(destination.label), style = MaterialTheme.typography.labelMedium) },
                alwaysShowLabel = true,
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                ),
            )
        }
        Spacer(Modifier.weight(1f))
    }
}

/**
 * Cambia de pestaña sin apilar pantallas: vuelve sobre Inicio (raíz tras el onboarding) y guarda
 * y restaura el estado de cada pestaña.
 */
fun NavController.navigateToTopLevel(destination: TopLevelDestination) {
    navigate(destination.route) {
        popUpTo<HomeRoute> { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

const val BOTTOM_BAR_TAG = "navigation_bar"
const val NAVIGATION_RAIL_TAG = "navigation_rail"

/**
 * Estructura de la app (#145): barra inferior en ventanas compactas y riel lateral en las medianas
 * y grandes, solo en los destinos de primer nivel. [content] recibe el modificador que le reserva
 * el espacio que no ocupa la navegación.
 */
@Composable
fun UniFlowNavigationScaffold(
    destination: NavDestination?,
    onSelect: (TopLevelDestination) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (Modifier) -> Unit,
) {
    val showNavigation = TopLevelDestination.of(destination) != null
    val useRail = currentWindowWidthClass().usesNavigationRail
    Scaffold(
        modifier = modifier,
        // Cada pantalla gestiona sus márgenes; aquí solo se reserva la barra inferior.
        contentWindowInsets = WindowInsets(0),
        bottomBar = { if (showNavigation && !useRail) UniFlowBottomBar(destination, onSelect) },
    ) { innerPadding ->
        Row(Modifier.padding(innerPadding).consumeWindowInsets(innerPadding)) {
            if (showNavigation && useRail) UniFlowNavigationRail(destination, onSelect)
            content(Modifier.weight(1f))
        }
    }
}
