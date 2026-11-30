package com.uniflow.app.feature.importing

import com.uniflow.app.domain.common.TransactionRunner
import com.uniflow.app.domain.repository.ImportRepository
import com.uniflow.app.domain.usecase.importing.CompleteExtractionUseCase
import com.uniflow.app.domain.usecase.importing.FailImportUseCase
import com.uniflow.app.domain.usecase.importing.StartImportReviewUseCase
import com.uniflow.app.domain.usecase.importing.StartImportUseCase
import com.uniflow.app.domain.usecase.program.ObserveActiveProgramUseCase
import com.uniflow.app.testing.FakeStudentProfileRepository
import com.uniflow.app.testing.FakeStudentProgramRepository
import com.uniflow.app.testing.FakeUserPreferencesRepository
import java.time.Clock
import com.uniflow.app.domain.usecase.importing.CheckImportDocumentUseCase
import com.uniflow.app.domain.usecase.importing.DocumentCheck
import com.uniflow.app.domain.usecase.importing.DocumentInfo
import com.uniflow.app.domain.usecase.importing.DocumentKind
import com.uniflow.app.domain.usecase.importing.DocumentText
import com.uniflow.app.domain.usecase.importing.InterpretCurriculumUseCase
import com.uniflow.app.domain.usecase.importing.PageText
import com.uniflow.app.domain.usecase.importing.ReadDocumentTextUseCase
import com.uniflow.app.domain.usecase.importing.RejectReason
import com.uniflow.app.domain.usecase.importing.TextExtraction
import com.uniflow.app.domain.model.ImportErrorCode
import com.uniflow.app.testing.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class ImportViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val files = mapOf(
        "content://pdf" to DocumentInfo("pensum.pdf", "application/pdf", 2_000, "%PDF-1.4".toByteArray()),
        "content://doc" to DocumentInfo("pensum.doc", "application/msword", 2_000, byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte())),
    )

    private val pages = DocumentText(2, listOf(PageText(1, "Semestre I\nMAT-101 Cálculo I", true), PageText(2, "", false)))

    // La revisión (#50) se prueba con Room en ImportReviewViewModelTest; aquí solo hace falta construirla.
    private val activeProgram = ObserveActiveProgramUseCase(FakeStudentProfileRepository(), FakeStudentProgramRepository(), FakeUserPreferencesRepository())
    private val startReview = run {
        val imports = unusedImports()
        val transactions = object : TransactionRunner { override suspend fun <T> run(block: suspend () -> T): T = block() }
        val clock = Clock.systemUTC()
        StartImportReviewUseCase(
            StartImportUseCase(FakeStudentProgramRepository(), imports, transactions, { "id" }, clock),
            CompleteExtractionUseCase(imports, transactions, { "id" }, clock),
            FailImportUseCase(imports, clock),
        )
    }

    private fun unusedImports(): ImportRepository = java.lang.reflect.Proxy.newProxyInstance(
        ImportRepository::class.java.classLoader,
        arrayOf(ImportRepository::class.java),
    ) { _, method, _ -> error("No se usa en esta prueba: ${method.name}") } as ImportRepository

    private fun viewModel(
        inspect: suspend (String) -> DocumentInfo? = { files[it] },
        extract: suspend (String) -> TextExtraction = { TextExtraction.Success(pages) },
    ) = mainDispatcherRule.track(ImportViewModel(CheckImportDocumentUseCase { inspect(it) }, ReadDocumentTextUseCase({ extract(it) }, { extract(it) }, { extract(it) }), InterpretCurriculumUseCase(), activeProgram, startReview, mainDispatcherRule.dispatcher))

    @Test
    fun documentoValido_seMuestraConSuTipo() = runTest {
        val vm = viewModel()
        vm.onDocumentPicked("content://pdf")
        val check = vm.uiState.value.check as DocumentCheck.Valid
        assertEquals(DocumentKind.PDF, check.kind)
        assertEquals("pensum.pdf", check.displayName)
        assertFalse(vm.uiState.value.isChecking)
    }

    @Test
    fun documentoInvalido_oInaccesible_explicaElMotivo() = runTest {
        val vm = viewModel()
        vm.onDocumentPicked("content://doc")
        assertEquals(RejectReason.LEGACY_WORD, (vm.uiState.value.check as DocumentCheck.Rejected).reason)
        vm.onDocumentPicked("content://no-existe")
        assertEquals(RejectReason.NOT_ACCESSIBLE, (vm.uiState.value.check as DocumentCheck.Rejected).reason)
    }

    @Test
    fun cancelarElSelector_noCambiaNada_yUnFalloInesperadoNoRompe() = runTest {
        val vm = viewModel()
        vm.onDocumentPicked(null)
        assertNull(vm.uiState.value.check)
        val failing = viewModel { throw IllegalStateException("proveedor roto") }
        failing.onDocumentPicked("content://pdf")
        assertEquals(RejectReason.NOT_ACCESSIBLE, (failing.uiState.value.check as DocumentCheck.Rejected).reason)
    }

    @Test
    fun leerPdf_muestraElTexto_yLosFallosTipados() = runTest {
        val vm = viewModel()
        vm.onRead()
        assertNull("Sin documento elegido no lee", vm.uiState.value.reading)
        vm.onDocumentPicked("content://pdf")
        vm.onRead()
        val read = vm.uiState.value.reading as TextExtraction.Success
        assertEquals(listOf(2), read.text.pagesNeedingOcr)
        assertFalse(vm.uiState.value.isReading)

        val protectedPdf = viewModel(extract = { TextExtraction.Failure(ImportErrorCode.PROTECTED_DOCUMENT) })
        protectedPdf.onDocumentPicked("content://pdf")
        protectedPdf.onRead()
        assertEquals(TextExtraction.Failure(ImportErrorCode.PROTECTED_DOCUMENT), protectedPdf.uiState.value.reading)

        val crashing = viewModel(extract = { throw IllegalStateException("roto") })
        crashing.onDocumentPicked("content://pdf")
        crashing.onRead()
        assertEquals(TextExtraction.Failure(ImportErrorCode.CORRUPT_DOCUMENT), crashing.uiState.value.reading)
    }

    @Test
    fun elegirOtroDocumento_borraLoLeido() = runTest {
        val vm = viewModel()
        vm.onDocumentPicked("content://pdf")
        vm.onRead()
        vm.onDocumentPicked("content://doc")
        assertNull(vm.uiState.value.reading)
        vm.onRead()
        assertNull("Un documento rechazado no se lee", vm.uiState.value.reading)
    }

    @Test
    fun leer_interpretaElPensum() = runTest {
        val vm = viewModel()
        vm.onDocumentPicked("content://pdf")
        vm.onRead()
        val interpretation = checkNotNull(vm.uiState.value.interpretation)
        assertEquals(listOf("Semestre I"), interpretation.curriculum.periods.map { it.name.value })
        assertEquals(listOf("Cálculo I"), interpretation.curriculum.allSubjects.map { it.name.value })
    }
}
