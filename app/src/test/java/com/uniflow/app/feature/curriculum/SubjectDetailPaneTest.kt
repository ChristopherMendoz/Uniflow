package com.uniflow.app.feature.curriculum

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.adaptive.DETAIL_PANE_TAG
import com.uniflow.app.core.designsystem.adaptive.LIST_PANE_TAG
import com.uniflow.app.core.designsystem.adaptive.ListDetailPane
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import com.uniflow.app.feature.curriculum.navigation.SubjectDetailPane
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Panel de lista y detalle del Pensum en ventanas expandidas (#147), con un detalle de prueba. */
@RunWith(AndroidJUnit4::class)
class SubjectDetailPaneTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private var selected by mutableStateOf<String?>(null)
    private val closes = mutableListOf<String?>()

    private fun string(id: Int) = composeRule.activity.getString(id)

    private fun show() {
        composeRule.setContent {
            UniFlowTheme {
                ListDetailPane(
                    list = {
                        Column {
                            Text("lista")
                            TextButton(onClick = { selected = "a" }) { Text("abrir a") }
                            TextButton(onClick = { selected = "b" }) { Text("abrir b") }
                        }
                    },
                    detail = { pane ->
                        SubjectDetailPane(selected, onClose = { closes += selected; selected = null }, modifier = pane) { id, close ->
                            Column {
                                Text("detalle $id")
                                TextButton(onClick = close) { Text("cerrar") }
                            }
                        }
                    },
                )
            }
        }
    }

    @Test
    fun conDosPaneles_sinSeleccion_muestraElEstadoVacio() {
        show()
        composeRule.onNodeWithTag(LIST_PANE_TAG).assertExists()
        composeRule.onNodeWithTag(DETAIL_PANE_TAG).assertExists()
        composeRule.onNodeWithText("lista").assertExists()
        composeRule.onNodeWithText(string(R.string.plan_pane_empty_title)).assertExists()
    }

    @Test
    fun elegirUnaAsignatura_muestraSuDetalleAlLado_yCambiarlaLoReemplaza() {
        show()
        composeRule.onNodeWithText("abrir a").performClick()
        composeRule.onNodeWithText("detalle a").assertExists()
        composeRule.onAllNodesWithText(string(R.string.plan_pane_empty_title)).assertCountEquals(0)
        // La lista sigue a la vista: no se navegó a otra pantalla.
        composeRule.onNodeWithText("lista").assertExists()

        composeRule.onNodeWithText("abrir b").performClick()
        composeRule.onNodeWithText("detalle b").assertExists()
        composeRule.onAllNodesWithText("detalle a").assertCountEquals(0)
    }

    @Test
    fun cerrarElDetalle_vuelveAlEstadoVacio() {
        show()
        composeRule.onNodeWithText("abrir a").performClick()
        composeRule.onNodeWithText("cerrar").performClick()
        composeRule.onNodeWithText(string(R.string.plan_pane_empty_title)).assertExists()
        composeRule.onAllNodesWithText("detalle a").assertCountEquals(0)
    }

    @Test
    fun atrasDelSistema_cierraElDetalle_yPermiteVolverAElegirLaMisma() {
        show()
        composeRule.onNodeWithText("abrir a").performClick()
        composeRule.onNodeWithText("detalle a").assertExists()

        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(string(R.string.plan_pane_empty_title)).assertExists()
        assertEquals("La selección siguió al panel", null, selected)

        composeRule.onNodeWithText("abrir a").performClick()
        composeRule.onNodeWithText("detalle a").assertExists()
    }
}
