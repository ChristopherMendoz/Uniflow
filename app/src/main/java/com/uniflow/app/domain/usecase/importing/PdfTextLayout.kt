package com.uniflow.app.domain.usecase.importing

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Carácter del texto digital de un PDF con su caja ya en píxeles de la imagen de la página
 * (#124). [fontSize] en puntos, tal como lo informa el PDF.
 */
data class PdfChar(
    val char: Char,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val fontSize: Float,
) {
    val height: Float get() = bottom - top
    val centerY: Float get() = (top + bottom) / 2f
}

/*
 * Líneas con posición a partir de los caracteres de un PDF digital (#124, IMPORT_PIPELINE §4.1):
 * el mismo formato que da el OCR, pero con el texto exacto. Sirve para leer una malla en
 * diagrama cuyo dibujo es una imagen y cuyo texto es digital.
 */
object PdfTextLayout {

    /** Diferencia relativa de tamaño de letra a partir de la cual dos textos van por separado (p. ej. los créditos). */
    private const val FONT_SIZE_TOLERANCE = 0.2f

    /** Hueco máximo dentro de una palabra, en alturas de letra. */
    private const val WORD_GAP = 0.3f

    /** Hueco máximo entre palabras de una línea, en alturas de letra. */
    private const val LINE_GAP = 1.0f

    /**
     * Agrupa [chars], en el orden del PDF, en palabras y líneas. Un espacio, un salto, un cambio
     * de tamaño de letra o un hueco grande separan palabras; un salto de renglón o un hueco aún
     * mayor separan líneas. Los caracteres sin caja (generados por el lector) solo separan.
     */
    fun lines(chars: List<PdfChar>): List<OcrLine> {
        val words = mutableListOf<MutableList<PdfChar>>()
        var current: MutableList<PdfChar>? = null
        for (c in chars) {
            if (c.char.isWhitespace() || c.char.isISOControl() || c.right <= c.left || c.bottom <= c.top) {
                current = null
                continue
            }
            val word = current
            current = if (word != null && continues(word, c, WORD_GAP)) word.also { it += c } else mutableListOf(c).also { words += it }
        }

        val lines = mutableListOf<MutableList<MutableList<PdfChar>>>()
        for (word in words) {
            val line = lines.lastOrNull()
            if (line != null && continues(line.last(), word.first(), LINE_GAP)) line += word else lines += mutableListOf(word)
        }
        return lines.map { line ->
            val parts = line.map { word -> line(word.joinToString("") { it.char.toString() }, word, emptyList()) }
            line(parts.joinToString(" ") { it.text }, line.flatten(), parts)
        }
    }

    /** [next] sigue a [previous] en la misma palabra o línea: misma altura, mismo tamaño y cerca a la derecha. */
    private fun continues(previous: List<PdfChar>, next: PdfChar, maxGap: Float): Boolean {
        val last = previous.last()
        val height = maxOf(previous.maxOf { it.height }, next.height)
        val top = previous.minOf { it.top }
        val bottom = previous.maxOf { it.bottom }
        val overlap = minOf(bottom, next.bottom) - maxOf(top, next.top)
        val sameRow = overlap >= 0.5f * minOf(bottom - top, next.height)
        val sameSize = abs(next.fontSize - last.fontSize) <= FONT_SIZE_TOLERANCE * maxOf(next.fontSize, last.fontSize)
        val gap = next.left - previous.maxOf { it.right }
        return sameRow && sameSize && gap <= maxGap * height && gap >= -0.5f * height
    }

    private fun line(text: String, chars: List<PdfChar>, words: List<OcrLine>) = OcrLine(
        text = text,
        left = chars.minOf { it.left }.roundToInt(),
        top = chars.minOf { it.top }.roundToInt(),
        right = chars.maxOf { it.right }.roundToInt(),
        bottom = chars.maxOf { it.bottom }.roundToInt(),
        confidence = 1f,
        words = words,
    )
}
