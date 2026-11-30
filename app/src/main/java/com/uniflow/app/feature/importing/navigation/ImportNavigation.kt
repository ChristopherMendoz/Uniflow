package com.uniflow.app.feature.importing.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.uniflow.app.feature.importing.ImportScreen
import com.uniflow.app.feature.importing.review.ImportReviewScreen
import kotlinx.serialization.Serializable

/** Importar el pensum del programa actual desde un documento. */
@Serializable
data object ImportRoute

/** Revisar y confirmar el borrador [reviewId] del programa [programId] (#50). */
@Serializable
data class ImportReviewRoute(val programId: String, val reviewId: String) {
    companion object {
        /** Claves de los argumentos en el SavedStateHandle (el nombre de cada propiedad). */
        const val ARG_PROGRAM_ID = "programId"
        const val ARG_REVIEW_ID = "reviewId"
    }
}

fun NavController.navigateToImport() = navigate(ImportRoute)

/**
 * La revisión sustituye a la pantalla de importación: al terminar (confirmar o descartar) se
 * vuelve a donde se empezó, normalmente el plan de estudios.
 */
fun NavController.navigateToImportReview(programId: String, reviewId: String) = navigate(ImportReviewRoute(programId, reviewId)) {
    popUpTo<ImportRoute> { inclusive = true }
}

fun NavGraphBuilder.importScreen(onBack: () -> Unit, onOpenReview: (programId: String, reviewId: String) -> Unit) {
    composable<ImportRoute> { ImportScreen(onBack = onBack, onOpenReview = onOpenReview) }
    composable<ImportReviewRoute> { ImportReviewScreen(onFinished = onBack) }
}
