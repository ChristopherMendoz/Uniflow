package com.uniflow.app.core.navigation

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import kotlinx.serialization.Serializable
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Verifica la convención de navegación (docs/ARCHITECTURE.md §7.1) con destinos de prueba
 * registrados igual que los de las features. El grafo real y el arranque condicionado se
 * prueban en `OnboardingFlowTest`, porque sus destinos dependen de Hilt.
 */
@RunWith(AndroidJUnit4::class)
class UniFlowNavHostTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var navController: NavHostController

    @Test
    fun destinoDeFeature_recibeSuArgumentoTipadoYAtrasVuelveAlInicio() {
        composeRule.setContent {
            navController = rememberNavController()
            UniFlowTheme { TestNavHost(navController) }
        }
        composeRule.onNodeWithText("inicio").assertExists()

        composeRule.runOnIdle { navController.navigate(DetailRoute(id = "abc")) }
        composeRule.onNodeWithText("destino abc").assertExists()

        // Botón atrás del sistema: lo recibe el dispatcher de la actividad, como en un dispositivo.
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }

        composeRule.onNodeWithText("inicio").assertExists()
        composeRule.runOnIdle { assertTrue(navController.currentDestination?.hasRoute<StartRoute>() == true) }
    }

    @Test
    fun pilaYEstadoDelDestino_sobrevivenALaRecreacion() {
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent {
            navController = rememberNavController()
            UniFlowTheme { TestNavHost(navController) }
        }

        composeRule.runOnIdle { navController.navigate(DetailRoute(id = "abc")) }
        composeRule.onNodeWithText("contador 0").performClick()
        composeRule.onNodeWithText("contador 1").assertExists()

        // Simula la destrucción y recreación (rotación o muerte del proceso).
        restorationTester.emulateSavedInstanceStateRestore()

        composeRule.onNodeWithText("destino abc").assertExists()
        composeRule.onNodeWithText("contador 1").assertExists()
        composeRule.runOnIdle {
            assertTrue(navController.currentDestination?.hasRoute<DetailRoute>() == true)
            assertTrue(navController.previousBackStackEntry?.destination?.hasRoute<StartRoute>() == true)
        }
    }

    @Composable
    private fun TestNavHost(navController: NavHostController) {
        NavHost(navController = navController, startDestination = StartRoute) {
            startScreen()
            detailScreen()
        }
    }
}

@Serializable
internal data object StartRoute

@Serializable
internal data class DetailRoute(val id: String)

private fun NavGraphBuilder.startScreen() {
    composable<StartRoute> { Text("inicio") }
}

private fun NavGraphBuilder.detailScreen() {
    composable<DetailRoute> { entry ->
        val route = entry.toRoute<DetailRoute>()
        var count by rememberSaveable { mutableIntStateOf(0) }
        Column {
            Text("destino ${route.id}")
            Button(onClick = { count++ }) { Text("contador $count") }
        }
    }
}
