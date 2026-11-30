package com.uniflow.app.core.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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
    NavigationBar(modifier = modifier) {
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
