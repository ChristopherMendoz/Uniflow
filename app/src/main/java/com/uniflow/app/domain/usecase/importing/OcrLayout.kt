package com.uniflow.app.domain.usecase.importing

import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * Reglas puras sobre el resultado del OCR (#47, IMPORT_PIPELINE §4): orden de lectura,
 * orientación y calidad. El motor (ML Kit) vive en la capa de datos; aquí solo se razona sobre
 * líneas con su posición, para poder probarlo sin el modelo.
 */

/**
 * Línea reconocida, con su caja en píxeles de la imagen ya orientada.
 * [confidence] de 0 a 1 según el motor; [angle] en grados, inclinación de la línea.
 */
data class OcrLine(
    val text: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val confidence: Float,
    val angle: Float = 0f,
    /**
     * Palabras de la línea con su propia caja. El OCR puede juntar en una sola línea textos
     * separados en la página (p. ej. los encabezados «I II III» de una malla).
     */
    val words: List<OcrLine> = emptyList(),
) {
    val height: Int get() = (bottom - top).coerceAtLeast(1)
    val centerY: Float get() = (top + bottom) / 2f
    val letters: Int get() = text.count { it.isLetter() }
}

object OcrLayout {

    /** Confianza media (ponderada por letras) por debajo de la cual la página se marca para revisar. */
    const val LOW_CONFIDENCE = 0.6f

    /** Inclinación a partir de la cual se considera que la imagen está girada, no solo torcida. */
    private const val ROTATED_ANGLE = 45f

    /**
     * Separación horizontal máxima, en alturas de línea, para unir dos líneas de la misma fila
     * (código y nombre de una tabla). Más lejos se consideran columnas distintas de un diagrama
     * y quedan en líneas separadas, para no mezclar asignaturas de períodos diferentes.
     */
    private const val MAX_ROW_GAP = 4f

    /**
     * Giros (en grados, sentido horario: 90, 180 o 270) que vale la pena probar si las líneas salen
     * inclinadas: la imagen está de lado o al revés. Vacío si el texto ya está derecho. Se proponen
     * los dos sentidos porque el signo del ángulo depende del motor; se queda el de mejor [score].
     */
    fun rotationsToTry(lines: List<OcrLine>): List<Int> {
        val angle = medianAngle(lines) ?: return emptyList()
        if (abs(angle) < ROTATED_ANGLE) return emptyList()
        val quarter = ((angle / 90f).roundToInt() * 90).mod(360)
        if (quarter == 0) return emptyList()
        return listOf(quarter, (360 - quarter).mod(360)).distinct()
    }

    /** Mediana del ángulo ponderada por letras; `null` sin texto. */
    private fun medianAngle(lines: List<OcrLine>): Float? {
        val weighted = lines.filter { it.letters > 0 }.sortedBy { it.angle }
        val total = weighted.sumOf { it.letters }
        if (total == 0) return null
        var accumulated = 0
        for (line in weighted) {
            accumulated += line.letters
            if (accumulated * 2 >= total) return line.angle
        }
        return weighted.last().angle
    }

    /** Puntuación para comparar orientaciones: letras reconocidas por su confianza. */
    fun score(lines: List<OcrLine>): Float = lines.sumOf { (it.letters * it.confidence).toDouble() }.toFloat()

    /** Confianza media ponderada por letras; `null` sin texto. */
    fun meanConfidence(lines: List<OcrLine>): Float? {
        val letters = lines.sumOf { it.letters }
        if (letters == 0) return null
        return (lines.sumOf { (it.letters * it.confidence).toDouble() } / letters).toFloat()
    }

    fun isLowQuality(lines: List<OcrLine>): Boolean = meanConfidence(lines)?.let { it < LOW_CONFIDENCE } ?: false

    /**
     * Texto en orden de lectura: filas de arriba abajo y, dentro de cada fila, de izquierda a
     * derecha, separadas por dos espacios (como las celdas de un PDF digital, que el intérprete
     * separa así). Una línea se une a una fila si está a su altura y cerca del vecino de la izquierda.
     */
    fun toText(lines: List<OcrLine>): String {
        val rows = mutableListOf<MutableList<OcrLine>>()
        for (line in lines.filter { it.text.isNotBlank() }.sortedWith(compareBy({ it.centerY }, { it.left }))) {
            val row = rows.lastOrNull { row -> row.any { sameRow(it, line) } }
            if (row != null) row += line else rows += mutableListOf(line)
        }
        return rows
            .sortedBy { row -> row.minOf { it.top } }
            .joinToString("\n") { row -> row.sortedBy { it.left }.joinToString("  ") { it.text.trim() } }
    }

    private fun sameRow(a: OcrLine, b: OcrLine): Boolean {
        val height = maxOf(a.height, b.height)
        val verticallyAligned = abs(a.centerY - b.centerY) * 2 < minOf(a.height, b.height)
        val gap = maxOf(a.left, b.left) - minOf(a.right, b.right)
        return verticallyAligned && gap <= MAX_ROW_GAP * height
    }

    /** Página reconocida: texto ordenado y normalizado, con su utilidad y calidad. */
    fun page(number: Int, lines: List<OcrLine>, diagram: CurriculumDiagram? = null): PageText {
        val text = TextQuality.normalize(toText(lines))
        return PageText(number, text, TextQuality.isUseful(text), fromOcr = true, lowQuality = isLowQuality(lines), diagram = diagram)
    }

    /** Alto de línea típico (mediana), para escalar la imagen antes de leer un diagrama; `null` con poco texto. */
    fun medianLineHeight(lines: List<OcrLine>): Int? {
        val heights = lines.filter { it.letters >= 2 }.map { it.height }.sorted()
        return heights.getOrNull(heights.size / 2)?.takeIf { heights.size >= DiagramReader.MIN_SUBJECTS }
    }
}

/** Qué páginas de un PDF pasan por OCR y cómo se combina con el texto digital (#47). */
object OcrPlan {

    /** El OCR tarda alrededor de un segundo por página: más allá la extracción queda parcial. */
    const val MAX_OCR_PAGES = 30

    /**
     * Páginas (desde 1) que se reconocen: las que no tienen texto útil y, si el documento solo
     * tiene títulos o su texto no forma un pensum, también las que sí (el plan es una imagen o un
     * diagrama).
     */
    fun pagesToRecognize(text: DocumentText): List<Int> {
        val pages = when {
            text.hasOnlySparseText -> text.pages
            // Con texto pero sin pensum reconocible: puede ser una malla en diagrama con texto
            // digital (recuadros y flechas), que solo se entiende viendo la página.
            text.hasUsefulText && CurriculumInterpreter.interpret("", text).curriculum.allSubjects.size < DiagramReader.MIN_SUBJECTS -> text.pages
            else -> text.pages.filter { !it.useful }
        }
        return pages.map { it.number }.take(MAX_OCR_PAGES)
    }

    /** Páginas con texto digital que se intentan leer como diagrama: cada una se renderiza una o dos veces. */
    const val MAX_DIGITAL_DIAGRAM_PAGES = 10

    /**
     * Páginas con texto digital que se intentan leer como malla en diagrama, con ese texto exacto y
     * sin OCR (#124): las útiles, si el texto solo no forma un pensum ordenado (ningún período, o
     * más asignaturas sueltas que dentro de un período). El dibujo puede ser una imagen con el texto
     * encima, o recuadros y flechas dibujados en el PDF.
     */
    fun digitalDiagramPages(text: DocumentText): List<Int> {
        if (!text.hasUsefulText) return emptyList()
        val curriculum = CurriculumInterpreter.interpret("", text).curriculum
        val placed = curriculum.periods.sumOf { it.subjects.size }
        if (curriculum.periods.isNotEmpty() && placed >= curriculum.unassigned.size) return emptyList()
        return text.pages.filter { it.useful }.map { it.number }.take(MAX_DIGITAL_DIAGRAM_PAGES)
    }

    /** Se queda con el OCR de una página si la digital no tenía texto útil o si el OCR leyó más. */
    fun merge(text: DocumentText, recognized: List<PageText>): DocumentText {
        val byNumber = recognized.associateBy { it.number }
        val pages = text.pages.map { digital ->
            val ocr = byNumber[digital.number] ?: return@map digital
            val better = ocr.useful && (ocr.diagram != null || !digital.useful || ocr.text.count { it.isLetter() } > digital.text.count { it.isLetter() })
            if (better) ocr else digital
        }
        return text.copy(pages = pages)
    }
}
