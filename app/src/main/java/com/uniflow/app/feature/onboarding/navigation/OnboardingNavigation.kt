package com.uniflow.app.feature.onboarding.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.uniflow.app.feature.onboarding.OnboardingScreen
import kotlinx.serialization.Serializable

/** Primer uso: creación del perfil local. Sin argumentos. */
@Serializable
data object OnboardingRoute

/** @param onCompleted se invoca una vez creado el perfil; el grafo raíz decide a dónde ir. */
fun NavGraphBuilder.onboardingScreen(onCompleted: () -> Unit) {
    composable<OnboardingRoute> {
        OnboardingScreen(onCompleted = onCompleted)
    }
}
