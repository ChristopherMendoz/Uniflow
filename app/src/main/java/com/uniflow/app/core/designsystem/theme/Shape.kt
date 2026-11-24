package com.uniflow.app.core.designsystem.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/*
 * Escala de formas (docs/DESIGN_SYSTEM.md §6):
 * - small: chips, etiquetas y elementos compactos.
 * - medium: campos, botones y contenedores pequeños.
 * - large: tarjetas y superficies principales.
 */
internal val UniFlowShapes: Shapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(28.dp),
)
