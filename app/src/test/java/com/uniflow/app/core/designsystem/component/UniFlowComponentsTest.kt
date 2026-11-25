package com.uniflow.app.core.designsystem.component

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
class UniFlowComponentsTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun string(id: Int) = composeRule.activity.getString(id)

    private fun setThemed(content: @Composable () -> Unit) {
        composeRule.setContent { UniFlowTheme { content() } }
    }

    // ---- Botones ----

    @Test
    fun botones_ejecutanSuAccionYCumplenElObjetivoTactil() {
        val clicks = mutableListOf<String>()
        setThemed {
            Column {
                PrimaryButton(text = "Primario", onClick = { clicks += "primario" })
                SecondaryButton(text = "Secundario", onClick = { clicks += "secundario" })
                DestructiveButton(text = "Destructivo", onClick = { clicks += "destructivo" })
            }
        }

        listOf("Primario", "Secundario", "Destructivo").forEach { label ->
            composeRule.onNodeWithText(label)
                .assertIsEnabled()
                .assertHasClickAction()
                .assertHeightIsAtLeast(48.dp)
                .performClick()
        }
        assertEquals(listOf("primario", "secundario", "destructivo"), clicks)
    }

    @Test
    fun botonDeshabilitado_noEjecutaLaAccion() {
        var clicked = false
        setThemed { PrimaryButton(text = "Guardar", onClick = { clicked = true }, enabled = false) }

        composeRule.onNodeWithText("Guardar").assertIsNotEnabled().performClick()
        assertFalse(clicked)
    }

    // ---- Estados ----

    @Test
    fun carga_seAnunciaConUnaDescripcionAccesible() {
        setThemed { LoadingState() }
        composeRule.onNodeWithContentDescription(string(R.string.state_loading)).assertExists()
    }

    @Test
    fun carga_conMensaje_loUsaComoDescripcion() {
        setThemed { LoadingState(message = "Cargando programas") }
        composeRule.onNodeWithContentDescription("Cargando programas").assertExists()
    }

    @Test
    fun vacio_muestraTituloComoEncabezadoExplicacionYAccionOpcional() {
        var clicked = false
        setThemed {
            EmptyState(
                title = "Sin programas",
                message = "Añade tu primer programa.",
                action = StateAction(label = "Añadir", onClick = { clicked = true }),
            )
        }

        composeRule.onNode(hasText("Sin programas") and isHeading()).assertExists()
        composeRule.onNodeWithText("Añade tu primer programa.").assertExists()
        composeRule.onNodeWithText("Añadir").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(true, clicked)
    }

    @Test
    fun vacio_sinAccion_noMuestraBoton() {
        setThemed { EmptyState(title = "Sin resultados", message = "Prueba con otra búsqueda.") }
        composeRule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick)).assertCountEquals(0)
    }

    @Test
    fun error_conReintento_ejecutaLaAccion() {
        var retries = 0
        setThemed { ErrorState(title = "No se pudo cargar", message = "Inténtalo de nuevo.", onRetry = { retries++ }) }

        composeRule.onNode(hasText("No se pudo cargar") and isHeading()).assertExists()
        composeRule.onNodeWithText(string(R.string.state_retry)).performClick()
        assertEquals(1, retries)
    }

    @Test
    fun error_sinReintento_noOfreceAccion() {
        setThemed { ErrorState(title = "Archivo dañado", message = "Elige otro respaldo.") }
        composeRule.onAllNodesWithText(string(R.string.state_retry)).assertCountEquals(0)
    }

    // El modo gráfico predeterminado de Robolectric no mide el texto (asigna 1 px por carácter);
    // el modo nativo usa la tipografía real y permite comprobar saltos de línea y desbordes.
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test
    fun conFuenteMaximaYPantallaPequena_ningunTextoSeRecorta() {
        val longText = "Texto largo que debe ocupar varias líneas en lugar de recortarse"
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) {
                UniFlowTheme {
                    Column(Modifier.width(SMALLEST_PHONE_WIDTH)) {
                        PrimaryButton(text = longText, onClick = {})
                        ErrorState(
                            title = longText,
                            message = longText,
                            onRetry = {},
                            modifier = Modifier.width(SMALLEST_PHONE_WIDTH),
                        )
                    }
                }
            }
        }

        val nodes = composeRule.onAllNodes(hasText(longText)).fetchSemanticsNodes()
        assertEquals(3, nodes.size)
        nodes.forEach { node ->
            val layouts = mutableListOf<TextLayoutResult>()
            node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
            val layout = layouts.single()
            assertFalse("Texto recortado (ancho ${layout.size.width}px): ${node.config.getOrNull(SemanticsProperties.Text)}", layout.hasVisualOverflow)
            assert(layout.lineCount > 1) { "Se esperaba que el texto ocupara varias líneas" }
        }
    }

    private companion object {
        /** Ancho de la pantalla de teléfono más pequeña habitual; 2× es la escala de fuente máxima de Android. */
        val SMALLEST_PHONE_WIDTH = 320.dp
    }
}
