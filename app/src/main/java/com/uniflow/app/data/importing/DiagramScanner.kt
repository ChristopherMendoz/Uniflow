package com.uniflow.app.data.importing

import android.graphics.Bitmap
import com.uniflow.app.domain.usecase.importing.CurriculumDiagram
import com.uniflow.app.domain.usecase.importing.DiagramReader
import com.uniflow.app.domain.usecase.importing.OcrLayout
import com.uniflow.app.domain.usecase.importing.OcrLine
import com.uniflow.app.domain.usecase.importing.Raster
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

/**
 * Lee una malla en diagrama de la imagen de una página (#47, #124, IMPORT_PIPELINE §4.1), con el
 * texto reconocido por OCR o el digital del PDF. Escala la imagen para que la tinta del texto mida
 * [DiagramReader.TARGET_INK_HEIGHT] px y, si la imagen da para ello, prueba también al doble: las
 * mallas de líneas finas y puntas pequeñas solo se leen bien así. Se queda con la mejor lectura.
 */
@Singleton
class DiagramScanner @Inject constructor() {

    /** Lee [bitmap] con [lines] (en sus píxeles). `null` si no es una malla o falta memoria. */
    fun scan(bitmap: Bitmap, lines: List<OcrLine>): CurriculumDiagram? {
        val ink = inkHeight(bitmap, lines) ?: return null
        var best: CurriculumDiagram? = null
        for (s in 1..MAX_SCALE) {
            val wanted = DiagramReader.targetInk(s) / ink
            val scale = minOf(wanted, maxSide(s).toFloat() / maxOf(bitmap.width, bitmap.height))
            // Al doble solo con píxeles de verdad: no se amplía la imagen ni se lee a otra escala.
            if (s > 1 && (wanted > MAX_UPSCALE || scale < wanted * 0.95f)) break
            best = DiagramReader.better(best, read(bitmap, lines, scale, s))
        }
        return best
    }

    /**
     * Mediana del alto de la tinta de hasta [INK_SAMPLE] líneas, en píxeles de [bitmap]; `null` si
     * hay poco texto para una malla o casi no hay texto oscuro.
     */
    fun inkHeight(bitmap: Bitmap, lines: List<OcrLine>): Int? {
        if (OcrLayout.medianLineHeight(lines) == null) return null
        val heights = lines.filter { it.letters >= 3 }.take(INK_SAMPLE).mapNotNull { line ->
            val left = line.left.coerceIn(0, bitmap.width - 1)
            val top = line.top.coerceIn(0, bitmap.height - 1)
            val width = (line.right.coerceAtMost(bitmap.width) - left).takeIf { it > 0 } ?: return@mapNotNull null
            val height = (line.bottom.coerceAtMost(bitmap.height) - top).takeIf { it > 0 } ?: return@mapNotNull null
            val pixels = IntArray(width * height)
            bitmap.getPixels(pixels, 0, width, left, top, width, height)
            DiagramReader.inkHeight(pixels, width, height).takeIf { it > 0 }
        }.sorted()
        return heights.getOrNull(heights.size / 2)?.takeIf { heights.size >= DiagramReader.MIN_SUBJECTS }
    }

    /** Lado mayor permitido de la imagen a escala [s] (memoria: unos 40 MB a escala 1 y 50 MB al doble). */
    fun maxSide(s: Int): Int = if (s == 1) MAX_DIAGRAM_SIDE_PX else MAX_DOUBLE_SIDE_PX

    /** Lee [bitmap] reducido o ampliado por [scale], a escala de lectura [s]. */
    fun read(bitmap: Bitmap, lines: List<OcrLine>, scale: Float, s: Int): CurriculumDiagram? {
        val width = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
        val height = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
        var scaled: Bitmap? = null
        return try {
            val image = if (width == bitmap.width && height == bitmap.height) bitmap else Bitmap.createScaledBitmap(bitmap, width, height, true).also { scaled = it }
            val pixels = IntArray(width * height)
            image.getPixels(pixels, 0, width, 0, 0, width, height)
            DiagramReader.read(Raster(width, height, pixels), lines.map { it.scaled(scale) }, s)
        } catch (e: OutOfMemoryError) {
            null
        } finally {
            scaled?.takeIf { it !== bitmap }?.recycle()
        }
    }

    companion object {
        /** Lado mayor de la imagen con la que se lee un diagrama a escala 1 (unos 40 MB en el peor caso). */
        const val MAX_DIAGRAM_SIDE_PX = 3200

        /** Lado mayor al doble de escala; más grande, no se intenta. */
        const val MAX_DOUBLE_SIDE_PX = 3600

        private const val MAX_SCALE = 2

        /**
         * Al doble, la imagen debe tener casi esa resolución: como mucho un 25 % de ampliación (una
         * foto pequeña ya llega ampliada para el OCR y su doble escala queda un poco por encima).
         */
        private const val MAX_UPSCALE = 1.25f

        private const val INK_SAMPLE = 200
    }
}

/** La misma línea con sus cajas multiplicadas por [factor]. */
internal fun OcrLine.scaled(factor: Float): OcrLine = copy(
    left = (left * factor).roundToInt(),
    top = (top * factor).roundToInt(),
    right = (right * factor).roundToInt(),
    bottom = (bottom * factor).roundToInt(),
    words = words.map { it.scaled(factor) },
)
