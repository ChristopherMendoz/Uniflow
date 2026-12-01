package com.uniflow.app.core.designsystem.adaptive

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Clase de ancho de la ventana (#145), con los mismos umbrales de Material 3: compacta (teléfono en
 * vertical), mediana (tableta pequeña, plegable abierto o teléfono en horizontal) y expandida
 * (tableta y ventanas grandes). Se calcula con el ancho disponible de la ventana, así que también
 * cambia al rotar, plegar o redimensionar en multiventana.
 */
enum class WindowWidthClass(
    /** Ancho máximo de los bloques de contenido en esta clase, para no estirar líneas ni tarjetas. */
    val contentMaxWidth: Dp,
) {
    COMPACT(480.dp),
    MEDIUM(600.dp),
    EXPANDED(720.dp),
    ;

    /** `true` si la navegación va en un riel lateral en lugar de la barra inferior. */
    val usesNavigationRail: Boolean get() = this != COMPACT

    companion object {
        const val MEDIUM_MIN_DP = 600
        const val EXPANDED_MIN_DP = 840

        fun of(widthDp: Int): WindowWidthClass = when {
            widthDp >= EXPANDED_MIN_DP -> EXPANDED
            widthDp >= MEDIUM_MIN_DP -> MEDIUM
            else -> COMPACT
        }
    }
}

/** Clase de ancho de la ventana actual. */
@Composable
@ReadOnlyComposable
fun currentWindowWidthClass(): WindowWidthClass = WindowWidthClass.of(LocalConfiguration.current.screenWidthDp)
