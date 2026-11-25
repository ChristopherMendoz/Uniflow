package com.uniflow.app.feature.records.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.uniflow.app.feature.records.form.AttemptFormScreen
import kotlinx.serialization.Serializable

/** Formulario de intento de la asignatura [subjectId] en el programa [programId]; nuevo si [attemptId] es nulo. */
@Serializable
data class AttemptFormRoute(val programId: String, val subjectId: String, val attemptId: String? = null) {
    companion object {
        /** Nombres de los argumentos en `SavedStateHandle`; deben coincidir con las propiedades. */
        const val ARG_PROGRAM_ID = "programId"
        const val ARG_SUBJECT_ID = "subjectId"
        const val ARG_ATTEMPT_ID = "attemptId"
    }
}

fun NavController.navigateToAttemptForm(programId: String, subjectId: String, attemptId: String? = null) =
    navigate(AttemptFormRoute(programId, subjectId, attemptId))

fun NavGraphBuilder.recordsScreens(onBack: () -> Unit) {
    composable<AttemptFormRoute> {
        AttemptFormScreen(onClose = onBack)
    }
}
