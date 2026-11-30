package com.uniflow.app.core.designsystem.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/*
 * Escala de formas (docs/DESIGN_SYSTEM.md §6), más redondeada con la identidad de #4:
 * - extraSmall: campos de texto (Material 3 los usa) y menús.
 * - small: chips, etiquetas y elementos compactos.
 * - medium: campos y contenedores pequeños.
 * - large: tarjetas y superficies principales.
 * - extraLarge: hojas y tarjetas destacadas.
 * Los botones principales son píldoras (forma de Material 3 por defecto).
 */
internal val UniFlowShapes: Shapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)
