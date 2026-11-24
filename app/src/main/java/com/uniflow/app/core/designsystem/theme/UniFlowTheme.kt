package com.uniflow.app.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable

/**
 * Tema raíz de UniFlow sobre Material 3.
 *
 * Sigue el modo claro/oscuro del sistema. El color dinámico (Material You) no se activa:
 * la decisión sobre la identidad de marca sigue pendiente (docs/DESIGN_SYSTEM.md §16).
 */
@Composable
fun UniFlowTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) UniFlowDarkColorScheme else UniFlowLightColorScheme

    CompositionLocalProvider(LocalSpacing provides Spacing()) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = UniFlowTypography,
            shapes = UniFlowShapes,
            content = content,
        )
    }
}

/** Acceso a los tokens propios de UniFlow que Material 3 no cubre. */
object UniFlowTheme {
    val spacing: Spacing
        @Composable
        @ReadOnlyComposable
        get() = LocalSpacing.current
}
