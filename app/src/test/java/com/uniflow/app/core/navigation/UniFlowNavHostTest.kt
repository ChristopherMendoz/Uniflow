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
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import com.uniflow.app.feature.home.navigation.HomeRoute
import com.uniflow.app.feature.home.navigation.homeScreen
import kotlinx.serialization.Serializable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UniFlowNavHostTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var navController: NavHostController

    private fun string(id: Int) = composeRule.activity.getString(id)

    @Test
    fun grafoRaiz_iniciaEnElDestinoDeInicio() {
        composeRule.setContent {
            navController = rememberNavController()
            UniFlowTheme { UniFlowNavHost(navController = navController) }
        }

        composeRule.onNodeWithText(string(R.string.home_tagline)).assertExists()
        composeRule.runOnIdle {
            assertTrue(navController.currentDestination?.hasRoute<HomeRoute>() == true)
            assertEquals(HomeRoute::class.qualifiedName, navController.graph.startDestinationRoute)
        }
    }

    @Test
    fun destinoDeFeature_seRegistraConLaConvencionYAtrasVuelveAlInicio() {
        composeRule.setContent {
            navController = rememberNavController()
            UniFlowTheme { TestNavHost(navController) }
        }

        composeRule.runOnIdle { navController.navigate(TestRoute(id = "abc")) }
        composeRule.onNodeWithText("destino abc").assertExists()

        // Botón atrás del sistema: lo recibe el dispatcher de la actividad, como en un dispositivo.
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }

        composeRule.onNodeWithText(string(R.string.home_tagline)).assertExists()
        composeRule.runOnIdle { assertTrue(navController.currentDestination?.hasRoute<HomeRoute>() == true) }
    }

    @Test
    fun pilaYEstadoDelDestino_sobrevivenALaRecreacion() {
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent {
            navController = rememberNavController()
            UniFlowTheme { TestNavHost(navController) }
        }

        composeRule.runOnIdle { navController.navigate(TestRoute(id = "abc")) }
        composeRule.onNodeWithText("contador 0").performClick()
        composeRule.onNodeWithText("contador 1").assertExists()

        // Simula la destrucción y recreación (rotación o muerte del proceso).
        restorationTester.emulateSavedInstanceStateRestore()

        composeRule.onNodeWithText("destino abc").assertExists()
        composeRule.onNodeWithText("contador 1").assertExists()
        composeRule.runOnIdle {
            assertTrue(navController.currentDestination?.hasRoute<TestRoute>() == true)
            assertTrue(navController.previousBackStackEntry?.destination?.hasRoute<HomeRoute>() == true)
        }
    }

    /** Grafo equivalente al raíz más un destino de prueba registrado con la misma convención. */
    @Composable
    private fun TestNavHost(navController: NavHostController) {
        NavHost(navController = navController, startDestination = HomeRoute) {
            homeScreen()
            testScreen()
        }
    }
}

@Serializable
private data class TestRoute(val id: String)

private fun NavGraphBuilder.testScreen() {
    composable<TestRoute> { entry ->
        val route = entry.toRoute<TestRoute>()
        var count by rememberSaveable { mutableIntStateOf(0) }
        Column {
            Text("destino ${route.id}")
            Button(onClick = { count++ }) { Text("contador $count") }
        }
    }
}
