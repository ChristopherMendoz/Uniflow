package com.uniflow.app.feature.organization.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.uniflow.app.feature.organization.OrganizationScreen
import com.uniflow.app.feature.organization.form.OrganizationFormScreen
import com.uniflow.app.feature.organization.form.OrganizationKind
import kotlinx.serialization.Serializable

/** Tareas y exámenes del programa actual. */
@Serializable
data object OrganizationRoute

/** Tarea o examen ([kind], nombre de [OrganizationKind]) del programa [programId]; nuevo si [itemId] es nulo. */
@Serializable
data class OrganizationFormRoute(val programId: String, val kind: String, val itemId: String? = null) {
    companion object {
        /** Nombres de los argumentos en `SavedStateHandle`; deben coincidir con las propiedades. */
        const val ARG_PROGRAM_ID = "programId"
        const val ARG_KIND = "kind"
        const val ARG_ITEM_ID = "itemId"
    }
}

fun NavController.navigateToOrganization() = navigate(OrganizationRoute)

fun NavController.navigateToOrganizationForm(programId: String, kind: OrganizationKind, itemId: String? = null) =
    navigate(OrganizationFormRoute(programId, kind.name, itemId))

fun NavGraphBuilder.organizationScreens(
    onBack: () -> Unit,
    onOpenForm: (programId: String, kind: OrganizationKind, itemId: String?) -> Unit,
) {
    composable<OrganizationRoute> {
        OrganizationScreen(onBack = onBack, onOpenForm = onOpenForm)
    }
    composable<OrganizationFormRoute> {
        OrganizationFormScreen(onClose = onBack)
    }
}
