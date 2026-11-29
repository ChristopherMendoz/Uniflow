package com.uniflow.app.core.designsystem.component

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.luminance
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/**
 * Iconos claros en la barra de estado mientras la pantalla tiene una cabecera de marca oscura
 * (#4). Al salir se vuelven a ajustar al fondo del tema.
 */
@Composable
fun LightStatusBarIcons() {
    val view = LocalView.current
    val lightBackground = MaterialTheme.colorScheme.background.luminance() > 0.5f
    if (view.isInEditMode) return
    DisposableEffect(lightBackground) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.isAppearanceLightStatusBars = false
        onDispose { controller?.isAppearanceLightStatusBars = lightBackground }
    }
}
