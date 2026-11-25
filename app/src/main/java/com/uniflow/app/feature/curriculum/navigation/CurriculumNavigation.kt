package com.uniflow.app.feature.curriculum.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.uniflow.app.feature.curriculum.plan.CurriculumPlanScreen
import com.uniflow.app.feature.curriculum.subject.SubjectDetailScreen
import kotlinx.serialization.Serializable

/** Plan curricular del programa actual. */
@Serializable
data object CurriculumPlanRoute

/** Detalle de una asignatura del plan. */
@Serializable
data class CurriculumSubjectRoute(val curriculumSubjectId: String) {
    companion object {
        /** Nombre del argumento en `SavedStateHandle`; debe coincidir con la propiedad. */
        const val ARG_ID = "curriculumSubjectId"
    }
}

fun NavController.navigateToCurriculumPlan() = navigate(CurriculumPlanRoute)

fun NavController.navigateToCurriculumSubject(curriculumSubjectId: String) = navigate(CurriculumSubjectRoute(curriculumSubjectId))

fun NavGraphBuilder.curriculumScreens(onBack: () -> Unit, onOpenSubject: (String) -> Unit) {
    composable<CurriculumPlanRoute> {
        CurriculumPlanScreen(onBack = onBack, onOpenSubject = onOpenSubject)
    }
    composable<CurriculumSubjectRoute> {
        SubjectDetailScreen(onBack = onBack)
    }
}
