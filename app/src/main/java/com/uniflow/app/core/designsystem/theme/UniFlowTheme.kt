package com.uniflow.app.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.uniflow.app.core.designsystem.adaptive.currentWindowWidthClass
import androidx.compose.runtime.ReadOnlyComposable

/**
 * Tema raíz de UniFlow sobre Material 3, con la identidad de marca de #4.
 *
 * Por defecto sigue el modo del sistema; Ajustes permite elegir claro u oscuro (ThemeMode). El
 * color dinámico (Material You) no se activa: la marca es fija.
 */
@Composable
fun UniFlowTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) UniFlowDarkColorScheme else UniFlowLightColorScheme
    val semantic = if (darkTheme) DarkSemanticColors else LightSemanticColors

    CompositionLocalProvider(LocalSpacing provides Spacing(maxContentWidth = currentWindowWidthClass().contentMaxWidth), LocalSemanticColors provides semantic) {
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

    /** Éxito y advertencia, coherentes con el tema claro u oscuro. */
    val semantic: SemanticColors
        @Composable
        @ReadOnlyComposable
        get() = LocalSemanticColors.current
}
