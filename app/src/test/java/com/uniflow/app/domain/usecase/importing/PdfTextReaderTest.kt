package com.uniflow.app.domain.usecase.importing

import com.uniflow.app.domain.model.ImportErrorCode
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Lectura por páginas y detección de texto útil (#46), sin PDFium (que es nativo). */
class PdfTextReaderTest {

    private class FakePages(private val texts: List<String>) : PdfPageSource {
        val read = mutableListOf<Int>()
        override val pageCount get() = texts.size
        override fun pageText(index: Int): String = texts[index].also { read += index }
        override fun close() = Unit
    }

    private val pensum = "Semestre I\r\nMAT-101  Cálculo I   \r\nFIS-101  Física General\r\n"

    @Test
    fun textoPorPagina_normalizado() {
        val text = PdfTextReader.read(FakePages(listOf(pensum, "Semestre II\nMAT-102 Cálculo II Requisito: MAT-101")))
        assertEquals(2, text.pageCount)
        assertEquals(listOf(1, 2), text.pages.map { it.number })
        assertEquals("Semestre I\nMAT-101  Cálculo I\nFIS-101  Física General", text.pages[0].text)
        assertTrue(text.hasUsefulText)
        assertTrue(text.pagesNeedingOcr.isEmpty())
        assertFalse(text.looksScanned)
    }

    @Test
    fun paginasSinTexto_necesitanOcr() {
        val text = PdfTextReader.read(FakePages(listOf(pensum, "", "  3  ", "- - - | | 12 34")))
        assertEquals(listOf(2, 3, 4), text.pagesNeedingOcr)
        assertTrue(PdfTextReader.read(FakePages(listOf("", " "))).looksScanned)
    }

    @Test
    fun soloEncabezados_seIdentificaComoPocoTexto() {
        // Como un PDF de diseño cuyo plan es una imagen: solo quedan el título, la leyenda y las columnas.
        val headings = "Plan de estudios de prueba\nFormación general\nBásicas\nPrerrequisito\nI II III IV V VI VII VIII IX X"
        assertTrue(PdfTextReader.read(FakePages(listOf(headings))).hasOnlySparseText)
        assertFalse("Sin texto es escaneado, no poco texto", PdfTextReader.read(FakePages(listOf(""))).hasOnlySparseText)
        val longPensum = (1..40).joinToString("\n") { "MAT-1$it  Asignatura de prueba número $it" }
        assertFalse(PdfTextReader.read(FakePages(listOf(headings, longPensum))).hasOnlySparseText)
    }

    @Test
    fun documentoLargo_seLeeHastaElLimite() {
        val pages = FakePages(List(PdfTextReader.MAX_PAGES + 5) { pensum })
        val text = PdfTextReader.read(pages)
        assertTrue(text.truncated)
        assertEquals(PdfTextReader.MAX_PAGES, text.pages.size)
        assertEquals("No lee más allá del límite", PdfTextReader.MAX_PAGES, pages.read.size)
        assertEquals(PdfTextReader.MAX_PAGES + 5, text.pageCount)
    }

    @Test
    fun calidad_delTexto() {
        assertFalse(TextQuality.isUseful("ABC"))
        assertTrue(TextQuality.isUseful("Programación I y Cálculo II"))
        assertFalse("Casi todo símbolos", TextQuality.isUseful("abcdefghijklmnopqrstuvwxyz" + "#".repeat(60)))
    }

    @Test
    fun cadaTipo_vaASuLector() = runTest {
        val useCase = ReadDocumentTextUseCase(
            { TextExtraction.Success(DocumentText(1, emptyList())) },
            { TextExtraction.Failure(ImportErrorCode.CORRUPT_DOCUMENT) },
            { TextExtraction.Failure(ImportErrorCode.OCR_UNAVAILABLE) },
        )
        assertTrue(useCase(DocumentKind.PDF, "content://x") is TextExtraction.Success)
        assertEquals("DOCX va a su lector", TextExtraction.Failure(ImportErrorCode.CORRUPT_DOCUMENT), useCase(DocumentKind.DOCX, "content://x"))
        assertEquals("Las imágenes van al OCR", TextExtraction.Failure(ImportErrorCode.OCR_UNAVAILABLE), useCase(DocumentKind.IMAGE, "content://x"))
    }
}
