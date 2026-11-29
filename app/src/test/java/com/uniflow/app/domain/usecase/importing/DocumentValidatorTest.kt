package com.uniflow.app.domain.usecase.importing

import com.uniflow.app.domain.model.ImportErrorCode
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Validación del documento elegido (#45): firma, tipo, extensión y tamaño. */
class DocumentValidatorTest {

    private val pdf = "%PDF-1.7\n".toByteArray()
    private val zip = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0, 0, 0, 0)
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A)
    private val webp = "RIFF\u0000\u0000\u0000\u0000WEBP".toByteArray(Charsets.ISO_8859_1)
    private val ole = byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte(), 0xA1.toByte())

    private fun check(name: String?, mime: String?, header: ByteArray, size: Long? = 1_000) = DocumentValidator.check(DocumentInfo(name, mime, size, header))

    private fun rejected(result: DocumentCheck) = result as DocumentCheck.Rejected

    @Test
    fun formatosAdmitidos_seReconocenPorSuContenido() {
        assertEquals(DocumentKind.PDF, (check("pensum.pdf", "application/pdf", pdf) as DocumentCheck.Valid).kind)
        assertEquals(DocumentKind.DOCX, (check("pensum.docx", DocumentValidator.MIME_DOCX, zip) as DocumentCheck.Valid).kind)
        val photo = check("foto.jpg", "image/jpeg", jpeg) as DocumentCheck.Valid
        assertEquals(DocumentKind.IMAGE, photo.kind)
        assertEquals("image/jpeg", photo.mimeType)
        assertEquals("image/png", (check("captura.png", "image/png", png) as DocumentCheck.Valid).mimeType)
        assertEquals("image/webp", (check("img.webp", "image/webp", webp) as DocumentCheck.Valid).mimeType)
    }

    @Test
    fun tipoGenericoONombreSinExtension_seAceptanPorElContenido() {
        assertEquals(DocumentKind.PDF, (check("descarga", "application/octet-stream", pdf) as DocumentCheck.Valid).kind)
        assertEquals(DocumentKind.PDF, (check(null, null, pdf) as DocumentCheck.Valid).kind)
        assertEquals("Sin nombre se usa uno genérico", "documento.pdf", (check(null, null, pdf) as DocumentCheck.Valid).displayName)
        assertEquals("Extensión ajena no contradice", DocumentKind.PDF, (check("pensum.tmp", null, pdf) as DocumentCheck.Valid).kind)
        assertEquals("ZIP declarado como DOCX por extensión", DocumentKind.DOCX, (check("plan.docx", "application/zip", zip) as DocumentCheck.Valid).kind)
    }

    @Test
    fun contenidoQueNoCorrespondeAlTipo_seRechaza() {
        assertEquals(RejectReason.CONTENT_MISMATCH, rejected(check("pensum.pdf", "application/pdf", jpeg)).reason)
        assertEquals(RejectReason.CONTENT_MISMATCH, rejected(check("foto.jpg", "image/jpeg", pdf)).reason)
        assertEquals("Un ZIP cualquiera no es un DOCX", RejectReason.UNKNOWN_FORMAT, rejected(check("datos.zip", "application/zip", zip)).reason)
        assertEquals(RejectReason.CONTENT_MISMATCH, rejected(check("pensum.docx", DocumentValidator.MIME_DOCX, "texto".toByteArray())).reason)
        assertEquals(ImportErrorCode.CORRUPT_DOCUMENT, rejected(check("pensum.pdf", "application/pdf", jpeg)).code)
    }

    @Test
    fun wordAntiguo_vacioYDesconocido() {
        val doc = rejected(check("pensum.doc", "application/msword", ole))
        assertEquals(RejectReason.LEGACY_WORD, doc.reason)
        assertEquals(ImportErrorCode.UNSUPPORTED_FORMAT, doc.code)
        assertEquals(RejectReason.EMPTY, rejected(check("vacio.pdf", "application/pdf", pdf, size = 0)).reason)
        assertEquals(RejectReason.EMPTY, rejected(check("vacio.pdf", "application/pdf", ByteArray(0), size = null)).reason)
        assertEquals(RejectReason.UNKNOWN_FORMAT, rejected(check("notas.txt", "text/plain", "hola".toByteArray())).reason)
    }

    @Test
    fun tamano_porFormato() {
        val tooBig = rejected(check("pensum.pdf", "application/pdf", pdf, size = DocumentValidator.MAX_PDF_BYTES + 1))
        assertEquals(RejectReason.TOO_LARGE, tooBig.reason)
        assertEquals(DocumentValidator.MAX_PDF_BYTES, tooBig.maxBytes)
        assertTrue(check("pensum.pdf", "application/pdf", pdf, size = DocumentValidator.MAX_PDF_BYTES) is DocumentCheck.Valid)
        assertEquals(RejectReason.TOO_LARGE, rejected(check("foto.png", "image/png", png, size = DocumentValidator.MAX_IMAGE_BYTES + 1)).reason)
        assertTrue("Tamaño desconocido: se comprobará al leer", check("pensum.pdf", "application/pdf", pdf, size = null) is DocumentCheck.Valid)
    }

    @Test
    fun archivoInaccesible() = runTest {
        val useCase = CheckImportDocumentUseCase { null }
        assertEquals(DocumentCheck.Rejected(ImportErrorCode.FILE_NOT_ACCESSIBLE, RejectReason.NOT_ACCESSIBLE), useCase("content://x"))
    }
}
