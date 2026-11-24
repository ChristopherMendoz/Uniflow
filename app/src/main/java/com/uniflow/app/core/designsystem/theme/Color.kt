package com.uniflow.app.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme

/*
 * La paleta de marca de UniFlow está pendiente de decisión (docs/DESIGN_SYSTEM.md §16).
 * Mientras tanto se usan los roles predeterminados de Material 3, centralizados aquí para
 * que las pantallas consuman siempre MaterialTheme.colorScheme y nunca colores literales.
 * Los colores semánticos adicionales (success, warning, info) se definirán junto con la paleta.
 */
internal val UniFlowLightColorScheme: ColorScheme = lightColorScheme()

internal val UniFlowDarkColorScheme: ColorScheme = darkColorScheme()
