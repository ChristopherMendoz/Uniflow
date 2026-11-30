package com.uniflow.app.domain.usecase.importing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Líneas con posición a partir de los caracteres de un PDF digital (#124). */
class PdfTextLayoutTest {

    /** [text] en una fila a partir de [x], con letras de 6 px de ancho y [size] de alto (y tamaño de letra). */
    private fun row(text: String, x: Float, top: Float, size: Float = 10f, gap: Float = 0f): List<PdfChar> =
        text.mapIndexed { i, c -> PdfChar(c, x + i * (6f + gap), top, x + i * (6f + gap) + 6f, top + size, size) }

    private val space = PdfChar(' ', 0f, 0f, 0f, 0f, 0f)

    @Test
    fun palabrasYLineas_porEspaciosYRenglones() {
        val chars = row("Bases", 10f, 100f) + space + row("de", 52f, 100f) + PdfChar('\n', 0f, 0f, 0f, 0f, 0f) + row("Datos", 20f, 114f)
        val lines = PdfTextLayout.lines(chars)
        assertEquals(listOf("Bases de", "Datos"), lines.map { it.text })
        assertEquals(listOf("Bases", "de"), lines[0].words.map { it.text })
        assertEquals(10, lines[0].left)
        assertEquals(100, lines[0].top)
        assertEquals(64, lines[0].right)
        assertEquals(1f, lines[0].confidence)
    }

    @Test
    fun otroTamanoDeLetra_vaAparte() {
        // Los créditos de un recuadro, más grandes y encimados al final del nombre.
        val chars = row("Gestores", 10f, 100f) + space + row("de", 64f, 100f) + row("3", 74f, 96f, size = 14f)
        val lines = PdfTextLayout.lines(chars)
        assertEquals(listOf("Gestores de", "3"), lines.map { it.text })
    }

    @Test
    fun huecoGrande_separaLineas_ySinCajaSoloSepara() {
        val far = row("Nombre", 10f, 100f) + row("Otro", 200f, 100f)
        assertEquals(listOf("Nombre", "Otro"), PdfTextLayout.lines(far).map { it.text })
        val split = row("Ab", 10f, 100f) + PdfChar('-', 22f, 100f, 22f, 110f, 10f) + row("cd", 22f, 100f)
        assertEquals("Un carácter sin caja corta la palabra", listOf("Ab", "cd"), PdfTextLayout.lines(split).single().words.map { it.text })
        assertTrue(PdfTextLayout.lines(emptyList()).isEmpty())
    }
}
