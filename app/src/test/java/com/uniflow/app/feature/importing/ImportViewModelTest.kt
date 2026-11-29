package com.uniflow.app.feature.importing

import com.uniflow.app.domain.usecase.importing.CheckImportDocumentUseCase
import com.uniflow.app.domain.usecase.importing.DocumentCheck
import com.uniflow.app.domain.usecase.importing.DocumentInfo
import com.uniflow.app.domain.usecase.importing.DocumentKind
import com.uniflow.app.domain.usecase.importing.RejectReason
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

    private fun viewModel(inspect: suspend (String) -> DocumentInfo? = { files[it] }) =
        mainDispatcherRule.track(ImportViewModel(CheckImportDocumentUseCase { inspect(it) }))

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
}
