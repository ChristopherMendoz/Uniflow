package com.uniflow.app.domain.usecase.importing

import com.uniflow.app.domain.model.ExtractionWarningCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Orden, orientación y calidad del OCR (#47), con líneas de muestra ficticias (sin el modelo). */
class OcrLayoutTest {

    private fun line(text: String, left: Int, top: Int, width: Int = text.length * 10, confidence: Float = 0.9f, angle: Float = 0f) =
        OcrLine(text, left, top, left + width, top + 20, confidence, angle)

    @Test
    fun filas_seUnenSoloSiEstanCerca() {
        val lines = listOf(
            line("Calculo I", left = 150, top = 52),
            line("MAT-101", left = 50, top = 50),
            line("Semestre I", left = 50, top = 10),
            // Otra columna de un diagrama, lejos: no se mezcla con la fila.
            line("Fisica II", left = 900, top = 50),
        )
        assertEquals("Semestre I\nMAT-101  Calculo I\nFisica II", OcrLayout.toText(lines))
    }

    @Test
    fun orientacion_soloSiLasLineasEstanDeLado() {
        assertTrue(OcrLayout.rotationsToTry(listOf(line("Plan de estudios", 0, 0, angle = 3f))).isEmpty())
        assertEquals(listOf(90, 270), OcrLayout.rotationsToTry(listOf(line("Plan de estudios", 0, 0, angle = 88f))))
        assertEquals(listOf(180), OcrLayout.rotationsToTry(listOf(line("Plan de estudios", 0, 0, angle = -178f))))
        assertTrue(OcrLayout.rotationsToTry(emptyList()).isEmpty())
    }

    @Test
    fun calidad_ponderadaPorLetras() {
        val good = listOf(line("Programacion Orientada a Objetos", 0, 0, confidence = 0.95f), line("x", 0, 40, confidence = 0.1f))
        assertFalse(OcrLayout.isLowQuality(good))
        assertTrue(OcrLayout.isLowQuality(listOf(line("Prngrarnacinn", 0, 0, confidence = 0.4f))))
        val page = OcrLayout.page(3, listOf(line("Prngrarnacinn Orientada a Objetns", 0, 0, confidence = 0.4f)))
        assertTrue(page.fromOcr && page.lowQuality && page.useful)
        assertEquals(3, page.number)
    }

    @Test
    fun plan_paginasSinTextoOConSoloTitulos() {
        val scanned = DocumentText(3, listOf(PageText(1, "Semestre I\n" + "MAT-101  Calculo I\n".repeat(80), true), PageText(2, "", false), PageText(3, "", false)))
        assertEquals(listOf(2, 3), OcrPlan.pagesToRecognize(scanned))
        val headings = DocumentText(1, listOf(PageText(1, "Plan de estudios de prueba\nI II III IV V", true)))
        assertEquals("Solo títulos: también se reconoce", listOf(1), OcrPlan.pagesToRecognize(headings))
    }

    @Test
    fun plan_diagramaConTextoDigital_soloSiElTextoNoFormaUnPensum() {
        // Nombres sueltos de una malla en diagrama (#124): sin períodos, se intenta leer la página como diagrama.
        val loose = DocumentText(1, listOf(PageText(1, "MALLA CURRICULAR\nCalculo I\n(MA2101)\nFisica I\n(FI2102)\nQuimica\n(QU2103)", true)))
        assertEquals(listOf(1), OcrPlan.digitalDiagramPages(loose))
        // Un pensum en texto con sus períodos no se toca.
        val table = DocumentText(1, listOf(PageText(1, "Semestre I\nMAT-101  Calculo I\nFIS-101  Fisica I\nSemestre II\nMAT-102  Calculo II", true)))
        assertTrue(OcrPlan.digitalDiagramPages(table).isEmpty())
        assertTrue("Sin texto útil no hay nada que leer", OcrPlan.digitalDiagramPages(DocumentText(1, listOf(PageText(1, "", false)))).isEmpty())
    }

    @Test
    fun plan_seQuedaConElOcrSoloSiAporta() {
        val digital = DocumentText(2, listOf(PageText(1, "Plan de estudios de prueba", true), PageText(2, "", false)))
        val ocr = listOf(
            PageText(1, "Plan de estudios de prueba\nSemestre I\nMAT-101  Calculo I", true, fromOcr = true),
            PageText(2, "", false, fromOcr = true),
        )
        val merged = OcrPlan.merge(digital, ocr)
        assertTrue("Leyó más que el texto digital", merged.pages[0].fromOcr)
        assertFalse("OCR vacío: se conserva la digital", merged.pages[1].fromOcr)
        assertEquals(listOf(2), merged.pagesNeedingOcr)
    }

    @Test
    fun interpretacion_marcaParaRevisarLoDeUnaPaginaDudosa() {
        val text = DocumentText(
            2,
            listOf(
                PageText(1, "Semestre I\nMAT-101  Calculo I", true),
                PageText(2, "Semestre II\nMAT-102  Calcnlo II", true, fromOcr = true, lowQuality = true),
            ),
        )
        val result = CurriculumInterpreter.interpret("pensum.jpg", text)
        val subjects = result.curriculum.allSubjects.associateBy { it.code.value }
        assertFalse(subjects.getValue("MAT-101").name.needsReview)
        assertTrue(subjects.getValue("MAT-102").name.needsReview)
        assertTrue(result.curriculum.periods[1].name.needsReview)
        assertEquals(listOf(2), result.warnings.filter { it.code == ExtractionWarningCode.LOW_QUALITY_TEXT }.map { it.page })
    }
}
