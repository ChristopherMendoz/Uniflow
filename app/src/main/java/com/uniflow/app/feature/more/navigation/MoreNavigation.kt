package com.uniflow.app.feature.more.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.uniflow.app.feature.more.MoreActions
import com.uniflow.app.feature.more.MoreScreen
import kotlinx.serialization.Serializable

/** Pestaña «Más»: el resto de secciones del programa y los ajustes. */
@Serializable
data object MoreRoute

fun NavGraphBuilder.moreScreen(actions: MoreActions) {
    composable<MoreRoute> { MoreScreen(actions) }
}
