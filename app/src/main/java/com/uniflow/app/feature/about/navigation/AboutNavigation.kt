package com.uniflow.app.feature.about.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.uniflow.app.feature.about.AboutScreen
import kotlinx.serialization.Serializable

/** Acerca de UniFlow: versión, creador, repositorio, tecnologías y licencias. */
@Serializable
data object AboutRoute

fun NavController.navigateToAbout() = navigate(AboutRoute)

fun NavGraphBuilder.aboutScreen(onBack: () -> Unit) {
    composable<AboutRoute> {
        AboutScreen(onBack = onBack)
    }
}
