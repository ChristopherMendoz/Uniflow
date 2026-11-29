package com.uniflow.app.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Contraste de la paleta de marca (#4, DESIGN_SYSTEM §3.4): 4.5:1 para texto normal y 3:1 para
 * indicadores y bordes, en tema claro y oscuro.
 */
class ColorContrastTest {

    private fun contrast(a: Color, b: Color): Double {
        val la = a.luminance() + 0.05
        val lb = b.luminance() + 0.05
        return maxOf(la, lb) / minOf(la, lb)
    }

    private fun assertContrast(name: String, foreground: Color, background: Color, minimum: Double) {
        val ratio = contrast(foreground, background)
        assertTrue("$name: %.2f < %.1f".format(ratio, minimum), ratio >= minimum)
    }

    private fun checkScheme(theme: String, s: ColorScheme, semantic: SemanticColors) {
        val text = 4.5
        val indicator = 3.0
        val cards = listOf("surfaceContainerHighest" to s.surfaceContainerHighest, "background" to s.background)
        listOf(
            "onPrimary/primary" to (s.onPrimary to s.primary),
            "onPrimaryContainer" to (s.onPrimaryContainer to s.primaryContainer),
            "onSecondary/secondary" to (s.onSecondary to s.secondary),
            "onSecondaryContainer" to (s.onSecondaryContainer to s.secondaryContainer),
            "onTertiary/tertiary" to (s.onTertiary to s.tertiary),
            "onTertiaryContainer" to (s.onTertiaryContainer to s.tertiaryContainer),
            "onError/error" to (s.onError to s.error),
            "onErrorContainer" to (s.onErrorContainer to s.errorContainer),
            "onBackground" to (s.onBackground to s.background),
            "onSurface" to (s.onSurface to s.surface),
            "onSurface/tarjeta" to (s.onSurface to s.surfaceContainerHighest),
            "onSurfaceVariant/surfaceVariant" to (s.onSurfaceVariant to s.surfaceVariant),
            "onSuccessContainer" to (semantic.onSuccessContainer to semantic.successContainer),
            "onWarningContainer" to (semantic.onWarningContainer to semantic.warningContainer),
        ).forEach { (name, pair) -> assertContrast("$theme $name", pair.first, pair.second, text) }

        // Texto de color sobre el fondo y sobre las tarjetas.
        cards.forEach { (surface, color) ->
            assertContrast("$theme primary/$surface", s.primary, color, text)
            assertContrast("$theme error/$surface", s.error, color, text)
            assertContrast("$theme onSurfaceVariant/$surface", s.onSurfaceVariant, color, text)
            assertContrast("$theme successText/$surface", semantic.successText, color, text)
            assertContrast("$theme warningText/$surface", semantic.warningText, color, text)
            assertContrast("$theme tertiary/$surface", s.tertiary, color, text)
            // Indicadores: anillo, iconos de estado y bordes de campos.
            assertContrast("$theme success/$surface", semantic.success, color, indicator)
            assertContrast("$theme warning/$surface", semantic.warning, color, indicator)
            assertContrast("$theme outline/$surface", s.outline, color, indicator)
        }
    }

    @Test
    fun temaClaro_cumpleLosUmbrales() = checkScheme("claro", UniFlowLightColorScheme, LightSemanticColors)

    @Test
    fun temaOscuro_cumpleLosUmbrales() = checkScheme("oscuro", UniFlowDarkColorScheme, DarkSemanticColors)

    @Test
    fun marca_textoSobreBotonesYCabecera() {
        assertContrast("blanco/azul eléctrico", BrandColors.White, BrandColors.ElectricBlue, 4.5)
        assertContrast("blanco/índigo", BrandColors.White, BrandColors.Indigo, 4.5)
        assertContrast("blanco/azul noche", BrandColors.White, BrandColors.Navy, 4.5)
        assertContrast("variante/azul noche", BrandColors.OnNavyVariant, BrandColors.Navy, 4.5)
        assertContrast("blanco/verde de la etiqueta", BrandColors.White, BrandColors.Green, 3.0)
    }
}
