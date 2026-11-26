package com.uniflow.app.feature.eligibility.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.uniflow.app.feature.eligibility.EligibilityScreen
import kotlinx.serialization.Serializable

/** Asignaturas del programa actual por elegibilidad ("¿Qué puedo cursar?"). */
@Serializable
data object EligibilityRoute

fun NavController.navigateToEligibility() = navigate(EligibilityRoute)

fun NavGraphBuilder.eligibilityScreen(onBack: () -> Unit, onOpenSubject: (curriculumSubjectId: String) -> Unit) {
    composable<EligibilityRoute> {
        EligibilityScreen(onBack = onBack, onOpenSubject = onOpenSubject)
    }
}
