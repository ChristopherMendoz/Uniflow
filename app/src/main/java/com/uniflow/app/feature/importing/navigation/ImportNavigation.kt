package com.uniflow.app.feature.importing.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.uniflow.app.feature.importing.ImportScreen
import kotlinx.serialization.Serializable

/** Importar el pensum del programa actual desde un documento. */
@Serializable
data object ImportRoute

fun NavController.navigateToImport() = navigate(ImportRoute)

fun NavGraphBuilder.importScreen(onBack: () -> Unit) {
    composable<ImportRoute> { ImportScreen(onBack = onBack) }
}
