package com.uniflow.app.core.navigation

import com.uniflow.app.feature.about.navigation.aboutScreen
import com.uniflow.app.feature.about.navigation.navigateToAbout
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import com.uniflow.app.feature.curriculum.navigation.curriculumScreens
import com.uniflow.app.feature.curriculum.navigation.navigateToCatalogPicker
import com.uniflow.app.feature.curriculum.navigation.navigateToCurriculumEditor
import com.uniflow.app.feature.curriculum.navigation.navigateToCurriculumPlan
import com.uniflow.app.feature.curriculum.navigation.navigateToSubjectForm
import com.uniflow.app.feature.curriculum.navigation.navigateToSubjectRequirements
import com.uniflow.app.feature.curriculum.navigation.navigateToCurriculumSubject
import com.uniflow.app.feature.eligibility.navigation.eligibilityScreen
import com.uniflow.app.feature.eligibility.navigation.navigateToEligibility
import com.uniflow.app.feature.home.navigation.homeScreen
import com.uniflow.app.feature.more.MoreActions
import com.uniflow.app.feature.more.navigation.moreScreen
import com.uniflow.app.feature.importing.navigation.importScreen
import com.uniflow.app.feature.importing.navigation.navigateToImport
import com.uniflow.app.feature.importing.navigation.navigateToImportReview
import com.uniflow.app.feature.home.navigation.navigateToHome
import com.uniflow.app.feature.onboarding.navigation.OnboardingRoute
import com.uniflow.app.feature.periods.navigation.academicPeriodScreens
import com.uniflow.app.feature.periods.navigation.navigateToAcademicPeriodForm
import com.uniflow.app.feature.periods.navigation.navigateToAcademicPeriods
import com.uniflow.app.feature.onboarding.navigation.onboardingScreen
import com.uniflow.app.feature.planning.navigation.navigateToPlanning
import com.uniflow.app.feature.planning.navigation.planningScreen
import com.uniflow.app.feature.programs.navigation.navigateToActiveProgramPicker
import com.uniflow.app.feature.programs.navigation.navigateToProgramForm
import com.uniflow.app.feature.programs.navigation.navigateToProgramList
import com.uniflow.app.feature.programs.navigation.programsScreens
import com.uniflow.app.feature.records.navigation.navigateToAttemptForm
import com.uniflow.app.feature.records.navigation.navigateToTransferForm
import com.uniflow.app.feature.records.navigation.recordsScreens
import com.uniflow.app.feature.organization.navigation.navigateToOrganization
import com.uniflow.app.feature.organization.navigation.navigateToOrganizationForm
import com.uniflow.app.feature.organization.navigation.organizationScreens
import com.uniflow.app.feature.schedule.navigation.navigateToSchedule
import com.uniflow.app.feature.schedule.navigation.navigateToScheduleBlockForm
import com.uniflow.app.feature.schedule.navigation.scheduleScreens
import com.uniflow.app.feature.settings.navigation.navigateToSettings
import com.uniflow.app.feature.settings.navigation.settingsScreen

/**
 * Grafo de navegación raíz de UniFlow.
 *
 * Cada feature registra sus destinos con una extensión `NavGraphBuilder.<feature>Screen()`
 * declarada en `feature/<nombre>/navigation/` (convención en docs/ARCHITECTURE.md §7.1).
 * Este archivo solo compone esos registros y conecta las transiciones entre features.
 *
 * El botón atrás del sistema lo gestiona [NavHost], y [rememberNavController] guarda la pila
 * en el estado restaurable, por lo que sobrevive a rotaciones y a la recreación de la actividad.
 *
 * @param startDestination ruta inicial, decidida por [com.uniflow.app.UniFlowAppViewModel].
 */
@Composable
fun UniFlowNavHost(
    startDestination: Any,
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
) {
    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier,
    ) {
        onboardingScreen(
            onCompleted = {
                // El onboarding sale de la pila: atrás desde el inicio cierra la app, no vuelve al alta.
                navController.navigateToHome { popUpTo<OnboardingRoute> { inclusive = true } }
            },
        )
        homeScreen(
            onOpenPrograms = navController::navigateToProgramList,
            onChooseProgram = navController::navigateToActiveProgramPicker,
            onAddProgram = { navController.navigateToProgramForm() },
            onOpenPlan = navController::navigateToCurriculumPlan,
            onOpenPeriods = navController::navigateToAcademicPeriods,
            onOpenEligibility = navController::navigateToEligibility,
            onOpenPlanning = navController::navigateToPlanning,
            onOpenSchedule = navController::navigateToSchedule,
            onOpenOrganization = navController::navigateToOrganization,
            onOpenSettings = navController::navigateToSettings,
        )
        organizationScreens(
            onBack = { navController.popBackStack() },
            onOpenForm = { programId, kind, itemId -> navController.navigateToOrganizationForm(programId, kind, itemId) },
        )
        scheduleScreens(
            onBack = { navController.popBackStack() },
            onOpenPeriods = navController::navigateToAcademicPeriods,
            onOpenBlock = { programId, periodId, blockId, day -> navController.navigateToScheduleBlockForm(programId, periodId, blockId, day) },
        )
        moreScreen(
            MoreActions(
                onOpenSchedule = navController::navigateToSchedule,
                onOpenOrganization = navController::navigateToOrganization,
                onOpenEligibility = navController::navigateToEligibility,
                onOpenPeriods = navController::navigateToAcademicPeriods,
                onOpenPrograms = navController::navigateToProgramList,
                onOpenSettings = navController::navigateToSettings,
                onOpenAbout = navController::navigateToAbout,
            ),
        )
        settingsScreen(onBack = { navController.popBackStack() })
        aboutScreen(onBack = { navController.popBackStack() })
        planningScreen(
            onBack = { navController.popBackStack() },
            onOpenPeriods = navController::navigateToAcademicPeriods,
        )
        eligibilityScreen(
            onBack = { navController.popBackStack() },
            onOpenSubject = navController::navigateToCurriculumSubject,
        )
        academicPeriodScreens(
            onBack = { navController.popBackStack() },
            onOpenForm = { programId, periodId -> navController.navigateToAcademicPeriodForm(programId, periodId) },
        )
        curriculumScreens(
            onBack = { navController.popBackStack() },
            onOpenSubject = navController::navigateToCurriculumSubject,
            onOpenEditor = navController::navigateToCurriculumEditor,
            onAddSubject = { versionId, periodId -> navController.navigateToSubjectForm(versionId, periodId) },
            onEditSubject = { versionId, id -> navController.navigateToSubjectForm(versionId, curriculumSubjectId = id) },
            onEditRequirements = navController::navigateToSubjectRequirements,
            onOpenAttempt = { programId, subjectId, attemptId -> navController.navigateToAttemptForm(programId, subjectId, attemptId) },
            onOpenTransfer = { programId, subjectId -> navController.navigateToTransferForm(programId, subjectId) },
            onImport = navController::navigateToImport,
            onOpenCatalog = navController::navigateToCatalogPicker,
        )
        importScreen(onBack = { navController.popBackStack() }, onOpenReview = navController::navigateToImportReview)
        recordsScreens(onBack = { navController.popBackStack() })
        programsScreens(
            onBack = { navController.popBackStack() },
            onAddProgram = { navController.navigateToProgramForm() },
            onOpenProgram = { programId -> navController.navigateToProgramForm(programId) },
        )
    }
}
