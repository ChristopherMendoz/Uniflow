package com.uniflow.app.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Escala de espaciado basada en múltiplos de 4 dp (docs/DESIGN_SYSTEM.md §5).
 * Usar `UniFlowTheme.spacing` en lugar de valores arbitrarios en las pantallas.
 */
@Immutable
data class Spacing(
    val xxs: Dp = 4.dp,
    val xs: Dp = 8.dp,
    val sm: Dp = 12.dp,
    val md: Dp = 16.dp,
    val lg: Dp = 20.dp,
    val xl: Dp = 24.dp,
    val xxl: Dp = 32.dp,
    val xxxl: Dp = 40.dp,
    val huge: Dp = 48.dp,
    /** Tamaño mínimo recomendado para objetivos táctiles (docs/DESIGN_SYSTEM.md §10). */
    val minTouchTarget: Dp = 48.dp,
    /**
     * Ancho máximo de bloques de texto o estados centrados, para no estirar líneas en tabletas (§5).
     * El tema lo ajusta a la clase de ancho de la ventana (480, 600 o 720 dp; #145).
     */
    val maxContentWidth: Dp = 480.dp,
)

internal val LocalSpacing = staticCompositionLocalOf { Spacing() }
