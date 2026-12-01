package com.uniflow.app.feature.curriculum.navigation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.uniflow.app.core.designsystem.adaptive.ListDetailPane
import com.uniflow.app.core.designsystem.adaptive.WindowWidthClass
import com.uniflow.app.core.designsystem.adaptive.currentWindowWidthClass
import com.uniflow.app.feature.curriculum.catalog.CatalogPickerScreen
import com.uniflow.app.feature.curriculum.editor.CurriculumEditorScreen
import com.uniflow.app.feature.curriculum.plan.CurriculumPlanScreen
import com.uniflow.app.feature.curriculum.requirements.SubjectRequirementsScreen
import com.uniflow.app.feature.curriculum.subjectform.SubjectFormScreen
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

/** Editor del pensum personal del programa actual. */
@Serializable
data object CurriculumEditorRoute

/** Formulario de asignatura: nueva si [curriculumSubjectId] es nulo (en [periodId], que puede ser nulo). */
@Serializable
data class SubjectFormRoute(
    val versionId: String,
    val periodId: String? = null,
    val curriculumSubjectId: String? = null,
) {
    companion object {
        /** Nombres de los argumentos en `SavedStateHandle`; deben coincidir con las propiedades. */
        const val ARG_VERSION_ID = "versionId"
        const val ARG_PERIOD_ID = "periodId"
        const val ARG_SUBJECT_ID = "curriculumSubjectId"
    }
}

/** Requisitos y equivalencias de una asignatura del pensum personal. */
@Serializable
data class SubjectRequirementsRoute(val curriculumSubjectId: String) {
    companion object {
        /** Nombre del argumento en `SavedStateHandle`; debe coincidir con la propiedad. */
        const val ARG_ID = "curriculumSubjectId"
    }
}

/** Elegir del catálogo el pensum del programa [programId] (#22). */
@Serializable
data class CatalogPickerRoute(val programId: String) {
    companion object {
        /** Nombre del argumento en `SavedStateHandle`; debe coincidir con la propiedad. */
        const val ARG_PROGRAM_ID = "programId"
    }
}

fun NavController.navigateToCatalogPicker(programId: String) = navigate(CatalogPickerRoute(programId))

fun NavController.navigateToSubjectRequirements(curriculumSubjectId: String) = navigate(SubjectRequirementsRoute(curriculumSubjectId))

fun NavController.navigateToCurriculumEditor() = navigate(CurriculumEditorRoute)

fun NavController.navigateToSubjectForm(versionId: String, periodId: String? = null, curriculumSubjectId: String? = null) =
    navigate(SubjectFormRoute(versionId, periodId, curriculumSubjectId))

fun NavController.navigateToCurriculumPlan() = navigate(CurriculumPlanRoute)

fun NavController.navigateToCurriculumSubject(curriculumSubjectId: String) = navigate(CurriculumSubjectRoute(curriculumSubjectId))

fun NavGraphBuilder.curriculumScreens(
    onBack: () -> Unit,
    onOpenSubject: (String) -> Unit,
    onOpenEditor: () -> Unit,
    onAddSubject: (versionId: String, periodId: String?) -> Unit,
    onEditSubject: (versionId: String, curriculumSubjectId: String) -> Unit,
    onEditRequirements: (curriculumSubjectId: String) -> Unit,
    onOpenAttempt: (programId: String, subjectId: String, attemptId: String?) -> Unit,
    onOpenTransfer: (programId: String, subjectId: String) -> Unit,
    onImport: () -> Unit = {},
    onOpenCatalog: (programId: String) -> Unit = {},
) {
    composable<CurriculumPlanRoute> {
        if (currentWindowWidthClass() == WindowWidthClass.EXPANDED) {
            // Ventana expandida (#147): el detalle se ve al lado en vez de abrirse a pantalla completa.
            var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
            ListDetailPane(
                list = { pane ->
                    CurriculumPlanScreen(
                        onBack = onBack,
                        onOpenSubject = { selectedId = it },
                        onEdit = onOpenEditor,
                        onImport = onImport,
                        onOpenCatalog = onOpenCatalog,
                        modifier = pane,
                    )
                },
                detail = { pane ->
                    SubjectDetailPane(selectedId, onClose = { selectedId = null }, modifier = pane) { id, close ->
                        // `key` evita reutilizar el ViewModel de otra asignatura si cambia el destino.
                        key(id) { SubjectDetailScreen(onBack = close, onOpenAttempt = onOpenAttempt, onOpenTransfer = onOpenTransfer) }
                    }
                },
            )
        } else {
            CurriculumPlanScreen(onBack = onBack, onOpenSubject = onOpenSubject, onEdit = onOpenEditor, onImport = onImport, onOpenCatalog = onOpenCatalog)
        }
    }
    composable<CatalogPickerRoute> {
        CatalogPickerScreen(onClose = onBack)
    }
    composable<CurriculumEditorRoute> {
        CurriculumEditorScreen(onBack = onBack, onAddSubject = onAddSubject, onEditSubject = onEditSubject)
    }
    composable<SubjectFormRoute> {
        SubjectFormScreen(onClose = onBack, onEditRequirements = onEditRequirements)
    }
    composable<SubjectRequirementsRoute> {
        SubjectRequirementsScreen(onBack = onBack)
    }
    composable<CurriculumSubjectRoute> {
        SubjectDetailScreen(onBack = onBack, onOpenAttempt = onOpenAttempt, onOpenTransfer = onOpenTransfer)
    }
}
