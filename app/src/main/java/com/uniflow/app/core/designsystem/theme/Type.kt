package com.uniflow.app.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.uniflow.app.R

/*
 * Plus Jakarta Sans (#4, decisión del usuario), incluida en el APK: no se descarga nada y funciona
 * sin conexión. Licencia SIL OFL 1.1 en assets/licenses/PlusJakartaSans-OFL.txt. Se usan cuatro
 * pesos sobre la escala de Material 3 (docs/DESIGN_SYSTEM.md §4).
 */
val PlusJakartaSans = FontFamily(
    Font(R.font.plus_jakarta_sans_regular, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans_medium, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans_semibold, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans_bold, FontWeight.Bold),
)

private val base = Typography()

private fun TextStyle.jakarta(weight: FontWeight) = copy(fontFamily = PlusJakartaSans, fontWeight = weight)

internal val UniFlowTypography: Typography = Typography(
    displayLarge = base.displayLarge.jakarta(FontWeight.Bold),
    displayMedium = base.displayMedium.jakarta(FontWeight.Bold),
    displaySmall = base.displaySmall.jakarta(FontWeight.Bold),
    headlineLarge = base.headlineLarge.jakarta(FontWeight.Bold),
    headlineMedium = base.headlineMedium.jakarta(FontWeight.Bold),
    headlineSmall = base.headlineSmall.jakarta(FontWeight.Bold),
    titleLarge = base.titleLarge.jakarta(FontWeight.Bold),
    titleMedium = base.titleMedium.jakarta(FontWeight.SemiBold),
    titleSmall = base.titleSmall.jakarta(FontWeight.SemiBold),
    bodyLarge = base.bodyLarge.jakarta(FontWeight.Normal),
    bodyMedium = base.bodyMedium.jakarta(FontWeight.Normal),
    bodySmall = base.bodySmall.jakarta(FontWeight.Normal),
    labelLarge = base.labelLarge.jakarta(FontWeight.SemiBold),
    labelMedium = base.labelMedium.jakarta(FontWeight.Medium),
    labelSmall = base.labelSmall.jakarta(FontWeight.Medium),
)
