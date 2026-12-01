package com.uniflow.app.core.navigation

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.compose.runtime.getValue
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import com.uniflow.app.feature.home.navigation.HomeRoute
import kotlinx.serialization.Serializable
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@Serializable
private data object PantallaDeDetalleRoute

/**
 * Diseño adaptable (#145): la barra inferior se usa solo en ventanas compactas; en las medianas y
 * grandes la navegación pasa a un riel lateral y el ancho del contenido crece con límite.
 */
@RunWith(AndroidJUnit4::class)
class AdaptiveNavigationTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun string(id: Int) = composeRule.activity.getString(id)

    private fun show(start: Any = HomeRoute, onSelect: (TopLevelDestination) -> Unit = {}) {
        composeRule.setContent {
            UniFlowTheme {
                val navController = rememberNavController()
                val entry by navController.currentBackStackEntryAsState()
                UniFlowNavigationScaffold(destination = entry?.destination, onSelect = onSelect) { modifier ->
                    NavHost(navController, startDestination = start, modifier = modifier) {
                        composable<HomeRoute> { Text("contenido") }
                        composable<PantallaDeDetalleRoute> { Text("detalle") }
                    }
                }
            }
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h740dp")
    fun ventanaCompacta_usaLaBarraInferior() {
        show()
        composeRule.onNodeWithTag(BOTTOM_BAR_TAG).assertExists()
        composeRule.onAllNodesWithTag(NAVIGATION_RAIL_TAG).assertCountEquals(0)
        composeRule.onNodeWithText("contenido").assertExists()
    }

    @Test
    @Config(qualifiers = "w700dp-h900dp")
    fun ventanaMediana_usaElRiel() {
        show()
        composeRule.onNodeWithTag(NAVIGATION_RAIL_TAG).assertExists()
        composeRule.onAllNodesWithTag(BOTTOM_BAR_TAG).assertCountEquals(0)
        composeRule.onNodeWithText("contenido").assertExists()
    }

    @Test
    @Config(qualifiers = "w900dp-h600dp")
    fun ventanaExpandida_usaElRiel_conLosCuatroDestinos() {
        show()
        composeRule.onNodeWithTag(NAVIGATION_RAIL_TAG).assertExists()
        listOf(R.string.nav_home, R.string.nav_plan, R.string.nav_planning, R.string.nav_more).forEach {
            composeRule.onNodeWithText(string(it)).assertExists()
        }
    }

    @Test
    @Config(qualifiers = "w900dp-h600dp")
    fun elRiel_cambiaDeDestino() {
        val selected = mutableListOf<TopLevelDestination>()
        show(onSelect = { selected += it })
        composeRule.onNodeWithText(string(R.string.nav_more)).performClick()
        assertEquals(listOf(TopLevelDestination.MORE), selected)
    }

    @Test
    @Config(qualifiers = "w900dp-h600dp")
    fun destinoQueNoEsDePrimerNivel_noMuestraNavegacion() {
        show(start = PantallaDeDetalleRoute)
        composeRule.onNodeWithText("detalle").assertExists()
        composeRule.onAllNodesWithTag(NAVIGATION_RAIL_TAG).assertCountEquals(0)
        composeRule.onAllNodesWithTag(BOTTOM_BAR_TAG).assertCountEquals(0)
    }

    private fun maxContentWidth(): Dp {
        var width = 0.dp
        composeRule.setContent { UniFlowTheme { width = UniFlowTheme.spacing.maxContentWidth } }
        composeRule.waitForIdle()
        return width
    }

    @Test
    @Config(qualifiers = "w360dp-h740dp")
    fun anchoDeContenido_compacta() = assertEquals(480.dp, maxContentWidth())

    @Test
    @Config(qualifiers = "w700dp-h900dp")
    fun anchoDeContenido_mediana() = assertEquals(600.dp, maxContentWidth())

    @Test
    @Config(qualifiers = "w1000dp-h700dp")
    fun anchoDeContenido_expandida() = assertEquals(720.dp, maxContentWidth())
}
