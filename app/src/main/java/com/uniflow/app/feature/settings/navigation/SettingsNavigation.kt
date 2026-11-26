package com.uniflow.app.feature.settings.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.uniflow.app.feature.settings.SettingsScreen
import kotlinx.serialization.Serializable

/** Ajustes: respaldo y restauración (#52, #53). */
@Serializable
data object SettingsRoute

fun NavController.navigateToSettings() = navigate(SettingsRoute)

fun NavGraphBuilder.settingsScreen(onBack: () -> Unit) {
    composable<SettingsRoute> {
        SettingsScreen(onBack = onBack)
    }
}
