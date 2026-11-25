package com.uniflow.app.feature.programs.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.uniflow.app.feature.programs.form.ProgramFormScreen
import com.uniflow.app.feature.programs.list.ProgramListScreen
import kotlinx.serialization.Serializable

/** Lista de programas activos y archivados. */
@Serializable
data object ProgramListRoute

/** Formulario de programa: creación si [programId] es nulo, edición en otro caso. */
@Serializable
data class ProgramFormRoute(val programId: String? = null) {
    companion object {
        /** Nombre del argumento en `SavedStateHandle`; debe coincidir con la propiedad. */
        const val ARG_PROGRAM_ID = "programId"
    }
}

fun NavController.navigateToProgramList() = navigate(ProgramListRoute)

fun NavController.navigateToProgramForm(programId: String? = null) = navigate(ProgramFormRoute(programId))

fun NavGraphBuilder.programsScreens(
    onBack: () -> Unit,
    onAddProgram: () -> Unit,
    onOpenProgram: (String) -> Unit,
) {
    composable<ProgramListRoute> {
        ProgramListScreen(onBack = onBack, onAddProgram = onAddProgram, onOpenProgram = onOpenProgram)
    }
    composable<ProgramFormRoute> {
        ProgramFormScreen(onClose = onBack)
    }
}
