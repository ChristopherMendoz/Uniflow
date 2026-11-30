package com.uniflow.app.feature.importing

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.domain.model.ExtractedCurriculum
import com.uniflow.app.domain.model.ExtractedField
import com.uniflow.app.domain.model.ExtractedPeriod
import com.uniflow.app.domain.model.ExtractedRequirement
import com.uniflow.app.domain.model.ExtractedSubject
import com.uniflow.app.domain.model.ExtractionResult
import com.uniflow.app.domain.model.PeriodType
import com.uniflow.app.domain.model.RequirementKind
import com.uniflow.app.domain.usecase.curriculum.CurriculumPlanState
import com.uniflow.app.domain.usecase.importing.DocumentInput
import com.uniflow.app.domain.usecase.importing.DraftProblem
import com.uniflow.app.domain.usecase.importing.ImportResult
import com.uniflow.app.feature.importing.navigation.ImportReviewRoute
import com.uniflow.app.feature.importing.review.ImportReviewOutcome
import com.uniflow.app.feature.importing.review.ImportReviewUiState
import com.uniflow.app.feature.importing.review.ImportReviewViewModel
import com.uniflow.app.testing.CurriculumTestEnvironment
import com.uniflow.app.testing.MainDispatcherRule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Pantalla de revisión (#50): cargar, corregir, confirmar y descartar, con Room real. */
@RunWith(AndroidJUnit4::class)
class ImportReviewViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var env: CurriculumTestEnvironment

    @Before
    fun setUp() = runTest {
        env = CurriculumTestEnvironment()
        env.createProfileAndProgram("prog")
        env.selectProgram("prog")
    }

    @After
    fun tearDown() {
        mainDispatcherRule.cancelViewModels()
        env.close()
    }

    /** Malla de prueba en diagrama: columnas sin tipo («Período I») y un requisito sin resolver. */
    private val draft = ExtractionResult(
        documentName = "malla.pdf",
        detectedLanguage = "es",
        pageCount = 1,
        curriculum = ExtractedCurriculum(
            name = ExtractedField("Malla de prueba"),
            periods = listOf(
                ExtractedPeriod("p1", ExtractedField("Período I"), ExtractedField(1), listOf(ExtractedSubject("s1", ExtractedField(null, needsReview = false), ExtractedField("Álgebra")))),
                ExtractedPeriod(
                    "p2", ExtractedField("Período II"), ExtractedField(2),
                    listOf(ExtractedSubject("s2", ExtractedField(null, needsReview = false), ExtractedField("Álgebra Lineal"), listOf(ExtractedRequirement(RequirementKind.PASSED, 1, ExtractedField("Algebra")))))),
            ),
        ),
    )

    private suspend fun viewModel(): ImportReviewViewModel {
        val reviewId = (env.startImportReview("prog", DocumentInput("malla.pdf", "application/pdf", 1_000, null), draft) as ImportResult.Success).value
        val handle = SavedStateHandle(mapOf(ImportReviewRoute.ARG_PROGRAM_ID to "prog", ImportReviewRoute.ARG_REVIEW_ID to reviewId))
        return mainDispatcherRule.track(ImportReviewViewModel(env.getImportReview, env.saveImportDraft, env.confirmImport, env.discardImportReview, handle))
    }

    /** Room trabaja en sus propios hilos: se espera (con límite) al estado que cumpla [predicate]. */
    private suspend fun ImportReviewViewModel.await(predicate: (ImportReviewUiState) -> Boolean): ImportReviewUiState =
        withContext(Dispatchers.Default) { withTimeout(5_000) { uiState.first(predicate) } }

    private suspend fun ImportReviewViewModel.ready() = await { it is ImportReviewUiState.Ready } as ImportReviewUiState.Ready

    @Test
    fun corregirLosProblemas_permiteConfirmarYCreaElPensum() = runTest {
        val vm = viewModel()
        val loaded = vm.ready()
        assertTrue(loaded.problems.contains(DraftProblem.UnresolvedRequirement("s2")))
        assertTrue(loaded.problems.any { it is DraftProblem.PeriodWithoutType })

        vm.onSetMissingPeriodTypes(PeriodType.SEMESTER)
        vm.onResolveRequirement("s2", 0, "s1")
        assertTrue("Sin problemas", vm.ready().problems.isEmpty())

        vm.onConfirm("Importado")
        withContext(Dispatchers.Default) { withTimeout(5_000) { vm.outcome.first { it != null } } }
        assertEquals(ImportReviewOutcome.CONFIRMED, vm.outcome.value)
        val plan = (env.observePlan().first() as CurriculumPlanState.Ready).plan
        assertEquals("Malla de prueba", plan.curriculum.name)
        assertEquals(listOf("Álgebra", "Álgebra Lineal"), plan.sections.flatMap { it.subjects }.map { it.subject.name })
    }

    @Test
    fun conProblemas_noSeConfirma() = runTest {
        val vm = viewModel()
        vm.ready()
        vm.onConfirm("Importado")
        assertEquals(null, vm.outcome.value)
        assertTrue(env.observePlan().first() is CurriculumPlanState.NoCurriculum)
    }

    @Test
    fun lasCorrecciones_seGuardanEnElBorrador() = runTest {
        val vm = viewModel()
        vm.ready()
        vm.onRenameCurriculum("Mi malla")
        withContext(Dispatchers.Default) {
            withTimeout(5_000) {
                while (env.observeImports("prog").first().single().reviewId.let { id ->
                        (env.getImportReview("prog", id!!) as ImportResult.Success).value.draft.curriculum.name.value != "Mi malla"
                    }
                ) kotlinx.coroutines.delay(20)
            }
        }
    }

    @Test
    fun descartar_noCambiaElPensumYBorraElBorrador() = runTest {
        val vm = viewModel()
        vm.ready()
        vm.onDiscard()
        withContext(Dispatchers.Default) { withTimeout(5_000) { vm.outcome.first { it != null } } }
        assertEquals(ImportReviewOutcome.DISCARDED, vm.outcome.value)
        assertTrue(env.observeImports("prog").first().isEmpty())
        assertTrue(env.observePlan().first() is CurriculumPlanState.NoCurriculum)
    }
}
