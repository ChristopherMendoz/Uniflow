package com.uniflow.app.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/*
 * Paleta de marca de UniFlow (#4, docs/DESIGN_SYSTEM.md §3). Identidad azul y violeta con verde
 * para el progreso, aprobada por el usuario. Los pares de texto superan 4.5:1 y los indicadores
 * 3:1 (comprobado en ColorContrastTest). Las pantallas usan roles, nunca estos valores sueltos.
 */

/** Colores de marca: logo, degradados y la cabecera oscura, iguales en tema claro y oscuro. */
object BrandColors {
    /** Azul eléctrico: acciones principales. */
    val ElectricBlue = Color(0xFF2563EB)

    /** Índigo: final del degradado de los botones principales. */
    val Indigo = Color(0xFF4F46E5)

    /** Violeta: acentos y elementos destacados. */
    val Violet = Color(0xFF7C3AED)

    /** Cian: brillo del logo. */
    val Cyan = Color(0xFF22D3EE)

    /** Azul noche: fondos oscuros y cabecera. */
    val Navy = Color(0xFF0B1537)
    val NavyDeep = Color(0xFF070E26)

    /** Verde: progreso y estados aprobados. */
    val Green = Color(0xFF16A34A)
    val GreenLight = Color(0xFF4ADE80)

    val White = Color(0xFFFFFFFF)

    /** Texto secundario sobre la cabecera oscura (11.9:1 sobre Navy). */
    val OnNavyVariant = Color(0xFFC7D2FE)
}

internal val UniFlowLightColorScheme: ColorScheme = lightColorScheme(
    primary = Color(0xFF2563EB),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF1E3A8A),
    secondary = Color(0xFF4338CA),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE0E7FF),
    onSecondaryContainer = Color(0xFF312E81),
    tertiary = Color(0xFF7C3AED),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFEDE9FE),
    onTertiaryContainer = Color(0xFF4C1D95),
    background = Color(0xFFF1F5F9),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFF1F5F9),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE2E8F0),
    onSurfaceVariant = Color(0xFF475569),
    surfaceTint = Color(0xFF2563EB),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFFFFFFF),
    surfaceContainerHighest = Color(0xFFFFFFFF),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFE2E8F0),
    outline = Color(0xFF64748B),
    outlineVariant = Color(0xFFCBD5E1),
    error = Color(0xFFC81E1E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D),
    inverseSurface = Color(0xFF1E293B),
    inverseOnSurface = Color(0xFFF1F5F9),
    inversePrimary = Color(0xFF93C5FD),
    scrim = Color(0xFF000000),
)

internal val UniFlowDarkColorScheme: ColorScheme = darkColorScheme(
    primary = Color(0xFF60A5FA),
    onPrimary = Color(0xFF0B1537),
    primaryContainer = Color(0xFF1E3A8A),
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = Color(0xFFA5B4FC),
    onSecondary = Color(0xFF1E1B4B),
    secondaryContainer = Color(0xFF3730A3),
    onSecondaryContainer = Color(0xFFE0E7FF),
    tertiary = Color(0xFFC4B5FD),
    onTertiary = Color(0xFF2E1065),
    tertiaryContainer = Color(0xFF5B21B6),
    onTertiaryContainer = Color(0xFFEDE9FE),
    background = Color(0xFF0B1537),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF0B1537),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF24356E),
    onSurfaceVariant = Color(0xFFB6C2DD),
    surfaceTint = Color(0xFF60A5FA),
    surfaceContainerLowest = Color(0xFF070E26),
    surfaceContainerLow = Color(0xFF0F1B44),
    surfaceContainer = Color(0xFF12204D),
    surfaceContainerHigh = Color(0xFF172757),
    surfaceContainerHighest = Color(0xFF1C2E63),
    surfaceBright = Color(0xFF24356E),
    surfaceDim = Color(0xFF070E26),
    outline = Color(0xFF8A9AC4),
    outlineVariant = Color(0xFF2B3D78),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = Color(0xFFFEE2E2),
    inverseSurface = Color(0xFFF1F5F9),
    inverseOnSurface = Color(0xFF0F172A),
    inversePrimary = Color(0xFF2563EB),
    scrim = Color(0xFF000000),
)

/**
 * Roles semánticos que Material 3 no trae (DESIGN_SYSTEM §3.1): éxito, advertencia y las
 * categorías de los eventos. Cada uno con indicador (≥ 3:1) y contenedor con texto (≥ 4.5:1).
 */
@Immutable
data class SemanticColors(
    /** Progreso, aprobada (indicadores e iconos, ≥ 3:1). */
    val success: Color,
    /** Texto de éxito sobre el fondo o las tarjetas (≥ 4.5:1). */
    val successText: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    /** Pendiente, vencida pronto (indicadores e iconos, ≥ 3:1). */
    val warning: Color,
    /** Texto de advertencia sobre el fondo o las tarjetas (≥ 4.5:1). */
    val warningText: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
)

internal val LightSemanticColors = SemanticColors(
    success = Color(0xFF16A34A),
    successText = Color(0xFF15803D),
    successContainer = Color(0xFFDCFCE7),
    onSuccessContainer = Color(0xFF14532D),
    warning = Color(0xFFCC6F06),
    warningText = Color(0xFFB45309),
    warningContainer = Color(0xFFFEF3C7),
    onWarningContainer = Color(0xFF78350F),
)

internal val DarkSemanticColors = SemanticColors(
    success = Color(0xFF4ADE80),
    successText = Color(0xFF4ADE80),
    successContainer = Color(0xFF14532D),
    onSuccessContainer = Color(0xFFDCFCE7),
    warning = Color(0xFFFBBF24),
    warningText = Color(0xFFFBBF24),
    warningContainer = Color(0xFF78350F),
    onWarningContainer = Color(0xFFFEF3C7),
)

internal val LocalSemanticColors = staticCompositionLocalOf { LightSemanticColors }
