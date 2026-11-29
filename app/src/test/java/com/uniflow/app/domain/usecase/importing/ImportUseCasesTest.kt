package com.uniflow.app.domain.usecase.importing

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.domain.model.ExtractedCurriculum
import com.uniflow.app.domain.model.ExtractedField
import com.uniflow.app.domain.model.ExtractedPeriod
import com.uniflow.app.domain.model.ExtractedSubject
import com.uniflow.app.domain.model.ExtractionResult
import com.uniflow.app.domain.model.ImportErrorCode
import com.uniflow.app.domain.model.ImportJobStatus
import com.uniflow.app.domain.model.ImportReviewStatus
import com.uniflow.app.domain.model.ProgramStatus
import com.uniflow.app.domain.usecase.curriculum.CurriculumPlanState
import com.uniflow.app.testing.CurriculumTestEnvironment
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Ciclo de vida de una importación (#44) con Room real. */
@RunWith(AndroidJUnit4::class)
class ImportUseCasesTest {

    private lateinit var env: CurriculumTestEnvironment

    @Before
    fun setUp() = runTest {
        env = CurriculumTestEnvironment()
        env.createProfileAndProgram("prog")
        env.createProfileAndProgram("otro", "Otro programa")
        env.selectProgram("prog")
    }

    @After
    fun tearDown() = env.close()

    private val document = DocumentInput("pensum.pdf", "application/pdf", 1_000, "content://doc/1")

    private fun draft(vararg names: String) = ExtractionResult(
        documentName = "pensum.pdf",
        detectedLanguage = "es",
        pageCount = 1,
        curriculum = ExtractedCurriculum(
            name = ExtractedField("Plan"),
            periods = listOf(ExtractedPeriod("p1", ExtractedField("Semestre 1"), ExtractedField(1), names.mapIndexed { i, n -> ExtractedSubject("s$i", ExtractedField(null), ExtractedField(n)) })),
        ),
    )

    private suspend fun start(program: String = "prog") = (env.startImport(program, document) as ImportResult.Success).value

    @Test
    fun cicloCompleto_documentoEjecucionYBorrador() = runTest {
        val started = start()
        assertEquals(ImportJobStatus.RUNNING, env.imports.getJob(started.jobId)?.status)
        assertTrue("No conserva el original por defecto", env.imports.getDocument(started.documentId)?.retainedLocally == false)

        val reviewId = (env.completeExtraction(started.jobId, draft("Cálculo", "Física")) as ImportResult.Success).value
        assertEquals(ImportJobStatus.SUCCEEDED, env.imports.getJob(started.jobId)?.status)
        val review = (env.getImportReview("prog", reviewId) as ImportResult.Success).value
        assertEquals(ImportReviewStatus.IN_REVIEW, review.status)
        assertEquals(listOf("Cálculo", "Física"), review.draft.curriculum.allSubjects.map { it.name.value })

        assertEquals(ImportResult.Success(Unit), env.saveImportDraft("prog", reviewId, draft("Cálculo I")))
        assertEquals(listOf("Cálculo I"), (env.getImportReview("prog", reviewId) as ImportResult.Success).value.draft.curriculum.allSubjects.map { it.name.value })

        val summary = env.observeImports("prog").first().single()
        assertEquals(ImportJobStatus.SUCCEEDED, summary.jobStatus)
        assertEquals(reviewId, summary.reviewId)
        assertEquals("Una ejecución terminada no se vuelve a terminar", ImportResult.NotFound, env.failImport(started.jobId, ImportErrorCode.CORRUPT_DOCUMENT))
    }

    @Test
    fun borradorNoConfirmado_noApareceComoPensum() = runTest {
        val started = start()
        env.completeExtraction(started.jobId, draft("Cálculo"))
        val plan = env.observePlan().first()
        assertTrue("El programa sigue sin pensum", plan is CurriculumPlanState.NoCurriculum)
    }

    @Test
    fun fallos_yCancelacion() = runTest {
        val a = start()
        assertEquals(ImportResult.Success(Unit), env.failImport(a.jobId, ImportErrorCode.NO_EXTRACTABLE_TEXT))
        val failed = env.imports.getJob(a.jobId)!!
        assertEquals(ImportJobStatus.FAILED, failed.status)
        assertEquals(ImportErrorCode.NO_EXTRACTABLE_TEXT, failed.errorCode)
        assertTrue(failed.finishedAt != null)

        val b = start()
        assertEquals(ImportResult.Success(Unit), env.cancelImport(b.jobId))
        assertEquals(ImportJobStatus.CANCELLED, env.imports.getJob(b.jobId)?.status)
        assertEquals(ImportResult.NotFound, env.completeExtraction(b.jobId, draft("X")))
    }

    @Test
    fun borradorIncoherente_marcaLaEjecucionComoFallida() = runTest {
        val started = start()
        val repeated = draft("A", "B").let { d ->
            d.copy(curriculum = d.curriculum.copy(unassigned = listOf(ExtractedSubject("s0", ExtractedField(null), ExtractedField("Repetida")))))
        }
        assertEquals(ImportResult.Invalid(ImportErrorCode.VALIDATION_ERROR), env.completeExtraction(started.jobId, repeated))
        assertEquals(ImportErrorCode.VALIDATION_ERROR, env.imports.getJob(started.jobId)?.errorCode)
    }

    @Test
    fun programasDistintos_noSeMezclan_yDescartarBorraTodo() = runTest {
        val ajeno = start("otro")
        val reviewId = (env.completeExtraction(ajeno.jobId, draft("X")) as ImportResult.Success).value
        assertEquals(ImportResult.NotFound, env.getImportReview("prog", reviewId))
        assertEquals(ImportResult.NotFound, env.saveImportDraft("prog", reviewId, draft("Y")))
        assertEquals(ImportResult.NotFound, env.discardImport("prog", ajeno.documentId))
        assertTrue(env.observeImports("prog").first().isEmpty())

        assertEquals(ImportResult.Success(Unit), env.discardImport("otro", ajeno.documentId))
        assertNull(env.imports.getJob(ajeno.jobId))
        assertNull("En cascada", env.database.importDao().getReview(reviewId))
    }

    @Test
    fun revisionCerrada_noSeEdita() = runTest {
        val started = start()
        val reviewId = (env.completeExtraction(started.jobId, draft("A")) as ImportResult.Success).value
        assertTrue(env.imports.closeReview(reviewId, ImportReviewStatus.DISCARDED, env.now))
        assertEquals(ImportResult.NotFound, env.saveImportDraft("prog", reviewId, draft("B")))
    }

    @Test
    fun documentoInvalido_oProgramaInexistente() = runTest {
        assertEquals(ImportResult.Invalid(ImportErrorCode.VALIDATION_ERROR), env.startImport("prog", document.copy(displayName = " ")))
        assertEquals(ImportResult.NotFound, env.startImport("no-existe", document))
        assertTrue(env.programs.getProgram("prog")?.status == ProgramStatus.ACTIVE)
    }

    @Test
    fun borradorIlegibleEnLaBase_seInformaSinRomper() = runTest {
        val started = start()
        val reviewId = (env.completeExtraction(started.jobId, draft("A")) as ImportResult.Success).value
        env.database.openHelper.writableDatabase.execSQL("UPDATE import_review SET draft_json = '{roto' WHERE id = '$reviewId'")
        assertEquals(ImportResult.Invalid(ImportErrorCode.VALIDATION_ERROR), env.getImportReview("prog", reviewId))
        assertEquals("Se puede reemplazar por uno válido", ImportResult.Success(Unit), env.saveImportDraft("prog", reviewId, draft("B")))
    }
}
