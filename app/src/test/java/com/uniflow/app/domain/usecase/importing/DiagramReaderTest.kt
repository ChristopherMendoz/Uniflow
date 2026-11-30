package com.uniflow.app.domain.usecase.importing

import com.uniflow.app.domain.model.ExtractionWarningCode
import com.uniflow.app.domain.model.FieldConfidence
import com.uniflow.app.domain.model.PeriodType
import com.uniflow.app.domain.model.RequirementKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Mallas en diagrama con imágenes sintéticas, dibujadas a la escala de trabajo (texto de unos
 * 10 px): recuadros con borde de color, flechas de 4 px con punta y encabezados I, II, III.
 */
class DiagramReaderTest {

    private class Canvas(val width: Int, val height: Int) {
        val pixels = IntArray(width * height) { WHITE }

        fun fill(x1: Int, y1: Int, x2: Int, y2: Int, color: Int) {
            for (y in y1..y2) for (x in x1..x2) if (x in 0 until width && y in 0 until height) pixels[y * width + x] = color
        }

        fun box(x1: Int, y1: Int, x2: Int, y2: Int, color: Int) {
            fill(x1, y1, x2, y1 + 2, color)
            fill(x1, y2 - 2, x2, y2, color)
            fill(x1, y1, x1 + 2, y2, color)
            fill(x2 - 2, y1, x2, y2, color)
        }

        /** Flecha horizontal de [x1] a [x2] (hacia la derecha) con punta al final. */
        fun arrowRight(x1: Int, x2: Int, y: Int, color: Int, dotted: Boolean = false) {
            val shaftEnd = x2 - 16
            var x = x1
            while (x <= shaftEnd) {
                val end = if (dotted) minOf(x + 3, shaftEnd) else shaftEnd
                fill(x, y - 2, end, y + 1, color)
                x = if (dotted) x + 8 else shaftEnd + 1
            }
            for (t in 0..15) {
                val half = (15 - t) * 6 / 15
                fill(shaftEnd + t, y - half, shaftEnd + t, y + half, color)
            }
        }

        fun raster() = Raster(width, height, pixels)
    }

    private fun line(text: String, x: Int, y: Int) = OcrLine(text, x, y, x + text.length * 7, y + 14, 0.95f)

    /** Tres columnas: A → B (prerrequisito, verde) y B → C (precedencia, morado punteado), con leyenda. */
    private fun sample(): Pair<Raster, List<OcrLine>> {
        val canvas = Canvas(900, 600)
        val columns = listOf(100, 400, 700)
        val rows = listOf(200, 300, 400)
        val lines = mutableListOf<OcrLine>()
        listOf("I", "II", "III").forEachIndexed { i, label -> lines += line(label, columns[i] - 4, 140) }
        var n = 0
        for (c in columns.indices) for (r in rows.indices) {
            val x = columns[c] - 60
            val y = rows[r]
            canvas.box(x, y, x + 120, y + 62, BLUE)
            lines += line("Materia ${++n}", x + 20, y + 24)
        }
        // Materia 1 (I, fila 1) → Materia 4 (II, fila 1); Materia 4 → Materia 7 (III, fila 1).
        canvas.arrowRight(161, 339, 231, GREEN)
        canvas.arrowRight(461, 639, 231, PURPLE, dotted = true)
        // Leyenda arriba a la derecha.
        canvas.arrowRight(560, 620, 40, GREEN)
        lines += line("Prerrequisito", 630, 33)
        canvas.arrowRight(560, 620, 80, PURPLE, dotted = true)
        lines += line("Precedencia", 630, 73)
        lines += line("Malla curricular de prueba", 40, 30)
        return canvas.raster() to lines
    }

    @Test
    fun recuadrosColumnasYFlechasConSuTipo() {
        val (raster, lines) = sample()
        val diagram = DiagramReader.read(raster, lines)!!

        assertEquals(listOf(1, 2, 3), diagram.columns.map { it.sequence })
        assertTrue(diagram.columnsFromHeaders)
        assertEquals(9, diagram.subjects.size)
        assertEquals("Malla curricular de prueba", diagram.title)
        val byName = diagram.subjects.associateBy { it.name }
        assertEquals(1, byName.getValue("Materia 1").column)
        assertEquals(2, byName.getValue("Materia 4").column)

        val links = diagram.links.map { Triple(it.from, it.to, it.kind) }.toSet()
        val k = { name: String -> byName.getValue(name).key }
        assertEquals(
            setOf(
                Triple(k("Materia 1"), k("Materia 4"), RequirementKind.PASSED),
                Triple(k("Materia 4"), k("Materia 7"), RequirementKind.TAKEN),
            ),
            links,
        )
        assertTrue(diagram.links.all { it.certain })
        assertTrue(diagram.kindsFromLegend)
    }

    @Test
    fun encabezadosUnidosOMalLeidos_lasColumnasSalenDeLosRecuadros() {
        val (raster, lines) = sample()
        val withoutHeaders = lines.filterNot { it.text in setOf("I", "II", "III") }
        // Como lo devuelve el OCR del teléfono: «I II» en una sola línea (con sus palabras) y «III» leído como «IIII».
        val merged = OcrLine("I II", 96, 140, 404, 154, 0.9f, words = listOf(line("I", 96, 140), line("II", 396, 140)))
        val diagram = DiagramReader.read(raster, withoutHeaders + merged + line("IIII", 694, 140))!!
        assertEquals(listOf(1, 2, 3), diagram.columns.map { it.sequence })
        assertEquals(listOf("I", "II", "III"), diagram.columns.map { it.label })
        assertTrue(diagram.columnsFromHeaders)
        assertTrue(diagram.subjects.all { it.column != null })

        // Solo se leyó «II»: no basta para numerar; se numeran por posición y se revisan.
        val single = DiagramReader.read(raster, withoutHeaders + line("II", 396, 140))!!
        assertEquals(listOf(1, 2, 3), single.columns.map { it.sequence })
        assertFalse(single.columnsFromHeaders)
    }

    @Test
    fun pocosRecuadros_noEsUnDiagrama() {
        val canvas = Canvas(400, 200)
        canvas.box(40, 40, 160, 102, BLUE)
        assertNull(DiagramReader.read(canvas.raster(), listOf(line("Materia", 60, 64))))
    }

    @Test
    fun encabezadosYLeyenda() {
        assertEquals(4 to null, DiagramReader.headerOf("IV"))
        assertEquals("OCR que confunde la I", 2 to null, DiagramReader.headerOf("ll"))
        assertEquals(3, DiagramReader.headerOf("Semestre 3")?.first)
        assertNull(DiagramReader.headerOf("Matemática"))
        assertEquals(RequirementKind.PASSED, DiagramReader.legendKind("Prerrequisito"))
        assertEquals(RequirementKind.TAKEN, DiagramReader.legendKind("Precedencia"))
        assertEquals(RequirementKind.TAKEN, DiagramReader.legendKind("Correquisito"))
        assertNull(DiagramReader.legendKind("Formación general"))
        // Formato 2026 (#124): número romano de semestre con la S pegada.
        assertEquals(3 to PeriodType.SEMESTER, DiagramReader.headerOf("IIIS"))
        assertEquals(10 to PeriodType.SEMESTER, DiagramReader.headerOf("XS"))
        assertNull(DiagramReader.headerOf("S"))
    }

    /**
     * Formato 2026 (#124): encabezados «IS», código y créditos en cada recuadro, un recuadro alto,
     * leyenda con las muestras debajo del texto, un recuadro de ejemplo y una flecha negra de doble
     * punta entre dos asignaturas del mismo semestre.
     */
    private fun sample2026(): Pair<Raster, List<OcrLine>> {
        val canvas = Canvas(900, 650)
        val lines = mutableListOf<OcrLine>()
        listOf("IS" to 100, "IIS" to 400, "IIIS" to 700).forEach { (label, x) -> lines += line(label, x - 7, 140) }
        fun subject(name: String, code: String, x: Int, y: Int, bottom: Int = y + 62) {
            canvas.box(x, y, x + 120, bottom, BLUE)
            lines += line(name, x + 10, y + 20)
            lines += line("($code)", x + 10, y + 38)
            lines += line("3", x + 106, y + 3) // créditos
        }
        subject("Cálculo I", "MA2101", 40, 200)
        subject("Inglés I", "IN2105", 40, 300)
        subject("Dibujo", "DI2106", 40, 400)
        subject("Cálculo II", "MA2102", 340, 200)
        subject("Física I", "FI2103", 340, 300)
        subject("Química", "QU2104", 340, 400)
        // Trabajo final: un recuadro alto que ocupa varias filas.
        canvas.box(640, 200, 760, 462, BLUE)
        lines += line("Trabajo de", 660, 300)
        lines += line("Culminación", 660, 316)
        lines += line("(TC2199)", 660, 340)
        // Cálculo I → Cálculo II (morado) y Física I ↔ Química a la vez (negra, puntas en las dos).
        canvas.arrowRight(161, 339, 231, PURPLE)
        canvas.fill(298, 331, 301, 431, BLACK)
        canvas.arrowRight(298, 339, 331, BLACK)
        canvas.arrowRight(298, 339, 431, BLACK)
        // Leyenda: el texto arriba y la muestra debajo.
        lines += line("Requisito", 560, 20)
        canvas.arrowRight(560, 640, 50, GREEN)
        lines += line("Correquisito", 700, 20)
        canvas.arrowRight(700, 780, 50, PURPLE)
        // Recuadro de ejemplo de la leyenda.
        canvas.box(40, 540, 160, 602, BLUE)
        lines += line("Xxxxx", 60, 556)
        lines += line("(código)", 60, 574)
        return canvas.raster() to lines
    }

    @Test
    fun formato2026_codigosSemestresRecuadroAltoYCursarALaVez() {
        val (raster, lines) = sample2026()
        val diagram = DiagramReader.read(raster, lines)!!

        assertEquals(listOf("Semestre I", "Semestre II", "Semestre III"), diagram.columns.map { it.label })
        assertTrue(diagram.columns.all { it.type == PeriodType.SEMESTER })
        val byName = diagram.subjects.associateBy { it.name }
        assertEquals(
            "Sin créditos ni el recuadro de ejemplo",
            setOf("Cálculo I", "Inglés I", "Dibujo", "Cálculo II", "Física I", "Química", "Trabajo de Culminación"),
            byName.keys,
        )
        assertEquals("MA2101", byName.getValue("Cálculo I").code)
        assertEquals("TC2199", byName.getValue("Trabajo de Culminación").code)
        assertEquals(3, byName.getValue("Trabajo de Culminación").column)

        val k = { name: String -> byName.getValue(name).key }
        assertEquals(
            setOf(
                // El tipo sale de la muestra que está debajo de «Correquisito».
                Triple(k("Cálculo I"), k("Cálculo II"), RequirementKind.TAKEN),
                Triple(k("Física I"), k("Química"), RequirementKind.CONCURRENT),
                Triple(k("Química"), k("Física I"), RequirementKind.CONCURRENT),
            ),
            diagram.links.map { Triple(it.from, it.to, it.kind) }.toSet(),
        )
        assertTrue(diagram.links.all { it.certain })
        assertEquals(0, diagram.unresolvedLinks)
    }

    @Test
    fun formato2026_aDobleEscala_leeLoMismo() {
        val (raster, lines) = sample2026()
        // La misma malla al doble de tamaño, leída a escala 2.
        val big = IntArray(raster.width * 2 * raster.height * 2) { i ->
            val x = (i % (raster.width * 2)) / 2
            val y = (i / (raster.width * 2)) / 2
            raster.pixels[y * raster.width + x]
        }
        fun OcrLine.twice(): OcrLine = copy(left = left * 2, top = top * 2, right = right * 2, bottom = bottom * 2, words = words.map { it.twice() })
        val diagram = DiagramReader.read(Raster(raster.width * 2, raster.height * 2, big), lines.map { it.twice() }, scale = 2)!!
        assertEquals(7, diagram.subjects.size)
        assertEquals(setOf(RequirementKind.TAKEN, RequirementKind.CONCURRENT), diagram.links.map { it.kind }.toSet())
        assertEquals(3, diagram.links.size)
    }

    @Test
    fun mejorLectura_masAsignaturasYMasFlechasSeguras() {
        val (raster, lines) = sample()
        val full = DiagramReader.read(raster, lines)!!
        val fewer = full.copy(links = full.links.map { it.copy(certain = false) })
        assertEquals(full, DiagramReader.better(fewer, full))
        assertEquals(full, DiagramReader.better(full, null))
        assertNull(DiagramReader.better(null, null))
        assertEquals(full, DiagramReader.better(full.copy(subjects = full.subjects.drop(1)), full))
    }

    @Test
    fun altoDeTinta() {
        val width = 20
        val pixels = IntArray(width * 30) { WHITE }
        for (y in 8..17) pixels[y * width + 5] = BLACK
        assertEquals(10, DiagramReader.inkHeight(pixels, width, 30))
        assertEquals(0, DiagramReader.inkHeight(IntArray(width * 5) { WHITE }, width, 5))
    }

    @Test
    fun interpretacion_columnasComoPeriodosYFlechasComoRequisitos() {
        val diagram = CurriculumDiagram(
            title = "Malla curricular de prueba",
            columns = listOf(DiagramColumn(1, "I", 100), DiagramColumn(2, "II", 400)),
            columnsFromHeaders = true,
            subjects = listOf(
                DiagramSubject("d1", "Cálculo I", 1, DiagramBox(0, 0, 10, 10), lowConfidence = false),
                DiagramSubject("d2", "Física I", 1, DiagramBox(0, 20, 10, 30), lowConfidence = false),
                DiagramSubject("d3", "Cálculo II", 2, DiagramBox(30, 0, 40, 10), lowConfidence = true),
            ),
            links = listOf(
                DiagramLink("d1", "d3", RequirementKind.PASSED, certain = true),
                DiagramLink("d2", "d3", RequirementKind.TAKEN, certain = false),
            ),
            unresolvedLinks = 1,
            kindsFromLegend = true,
        )
        val text = DocumentText(1, listOf(PageText(1, "Malla curricular de prueba", true, fromOcr = true, diagram = diagram)))
        val result = CurriculumInterpreter.interpret("malla.pdf", text)

        assertEquals("Malla curricular de prueba", result.curriculum.name.value)
        assertEquals(listOf("Período I", "Período II"), result.curriculum.periods.map { it.name.value })
        assertEquals(listOf(1, 2), result.curriculum.periods.map { it.sequence.value })
        val calculo2 = result.curriculum.periods[1].subjects.single()
        assertEquals("Cálculo II", calculo2.name.value)
        assertTrue("OCR dudoso: se revisa", calculo2.name.needsReview)
        assertFalse("Sin código no es un dato dudoso", calculo2.code.needsReview)
        val requirements = calculo2.requirements.associateBy { it.reference.value }
        assertEquals(RequirementKind.PASSED, requirements.getValue("Cálculo I").kind)
        assertEquals(RequirementKind.TAKEN, requirements.getValue("Física I").kind)
        assertEquals(FieldConfidence.LOW, requirements.getValue("Física I").reference.confidence)
        assertTrue(requirements.values.all { it.group == 1 && it.resolvedSubjectKey != null })
        assertTrue(result.warnings.any { it.code == ExtractionWarningCode.UNREADABLE_LINK })
    }

    @Test
    fun interpretacion_codigoYSemestreDelFormato2026() {
        val diagram = CurriculumDiagram(
            title = "Ingeniería de prueba",
            columns = listOf(DiagramColumn(1, "Semestre I", 100, PeriodType.SEMESTER)),
            columnsFromHeaders = true,
            subjects = listOf(
                DiagramSubject("d1", "Física I", 1, DiagramBox(0, 0, 10, 10), lowConfidence = false, code = "FI2101"),
                DiagramSubject("d2", "Química", 1, DiagramBox(0, 20, 10, 30), lowConfidence = false, code = "QU2102"),
            ),
            links = listOf(
                DiagramLink("d1", "d2", RequirementKind.CONCURRENT, certain = true),
                DiagramLink("d2", "d1", RequirementKind.CONCURRENT, certain = true),
            ),
            unresolvedLinks = 0,
            kindsFromLegend = true,
        )
        val result = CurriculumInterpreter.interpret("malla.pdf", DocumentText(1, listOf(PageText(1, "texto", true, diagram = diagram))))
        val period = result.curriculum.periods.single()
        assertEquals("Semestre I", period.name.value)
        assertEquals(PeriodType.SEMESTER, period.periodType)
        assertEquals(listOf("FI2101", "QU2102"), period.subjects.map { it.code.value })
        assertTrue(period.subjects.all { s -> s.requirements.single().kind == RequirementKind.CONCURRENT })
        assertTrue("A la vez mutuo no es un ciclo", result.warnings.none { it.code == ExtractionWarningCode.REQUIREMENT_CYCLE })
    }

    private companion object {
        const val WHITE = 0xFFFFFFFF.toInt()
        const val BLACK = 0xFF000000.toInt()
        const val BLUE = 0xFF4A5FC1.toInt()
        const val GREEN = 0xFF5FC459.toInt()
        const val PURPLE = 0xFF7C44A4.toInt()
    }
}
