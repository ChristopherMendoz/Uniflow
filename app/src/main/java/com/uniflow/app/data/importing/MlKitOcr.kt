package com.uniflow.app.data.importing

import android.graphics.Bitmap
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.uniflow.app.domain.usecase.importing.CurriculumDiagram
import com.uniflow.app.domain.usecase.importing.DiagramReader
import com.uniflow.app.domain.usecase.importing.OcrLayout
import com.uniflow.app.domain.usecase.importing.OcrLine
import com.uniflow.app.domain.usecase.importing.PageText
import com.uniflow.app.domain.usecase.importing.Raster
import kotlinx.coroutines.suspendCancellableCoroutine
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.roundToInt

/** El motor de OCR no está disponible en este dispositivo (`OCR_UNAVAILABLE`). */
class OcrUnavailableException(cause: Throwable) : Exception("OCR no disponible", cause)

/**
 * OCR local con ML Kit Text Recognition v2 y el modelo incluido en la app (#43, #47,
 * IMPORT_PIPELINE §4): funciona sin conexión desde el primer uso y la imagen no sale del
 * teléfono. No escribe el texto reconocido en logs.
 */
@Singleton
class MlKitOcr @Inject constructor() {

    // El reconocedor carga el modelo una vez; se reutiliza mientras viva la app.
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    /**
     * Reconoce [bitmap] como la página [number]. Si las líneas salen de lado o al revés, prueba
     * girando la imagen y se queda con la orientación que reconoce más texto con más confianza.
     */
    suspend fun recognizePage(number: Int, bitmap: Bitmap): PageText {
        var best = recognize(bitmap, rotation = 0)
        var bestRotation = 0
        for (rotation in OcrLayout.rotationsToTry(best)) {
            val rotated = recognize(bitmap, rotation)
            if (OcrLayout.score(rotated) > OcrLayout.score(best)) {
                best = rotated
                bestRotation = rotation
            }
        }
        // Las cajas de las líneas están en la imagen ya girada: el diagrama solo se lee sin giro.
        val diagram = if (bestRotation == 0) diagramOf(bitmap, best) else null
        return OcrLayout.page(number, best, diagram)
    }

    /**
     * Malla en diagrama (recuadros y flechas), leída de los píxeles a la escala en la que la tinta
     * del texto mide [DiagramReader.TARGET_INK_HEIGHT] px. Sin memoria suficiente, se sigue solo con el texto.
     */
    private fun diagramOf(bitmap: Bitmap, lines: List<OcrLine>): CurriculumDiagram? {
        if (OcrLayout.medianLineHeight(lines) == null) return null
        val ink = inkHeight(bitmap, lines) ?: return null
        val scale = minOf(
            DiagramReader.TARGET_INK_HEIGHT / ink,
            MAX_DIAGRAM_SIDE_PX.toFloat() / maxOf(bitmap.width, bitmap.height),
        )
        val width = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
        val height = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
        var scaled: Bitmap? = null
        return try {
            val image = if (width == bitmap.width && height == bitmap.height) bitmap else Bitmap.createScaledBitmap(bitmap, width, height, true).also { scaled = it }
            val pixels = IntArray(width * height)
            image.getPixels(pixels, 0, width, 0, 0, width, height)
            DiagramReader.read(Raster(width, height, pixels), lines.map { it.scaled(scale) })
        } catch (e: OutOfMemoryError) {
            null
        } finally {
            scaled?.takeIf { it !== bitmap }?.recycle()
        }
    }

    /** Mediana del alto de la tinta de hasta [INK_SAMPLE] líneas; `null` si casi no hay texto oscuro. */
    private fun inkHeight(bitmap: Bitmap, lines: List<OcrLine>): Int? {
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

    private fun OcrLine.scaled(factor: Float): OcrLine = copy(
        left = (left * factor).roundToInt(),
        top = (top * factor).roundToInt(),
        right = (right * factor).roundToInt(),
        bottom = (bottom * factor).roundToInt(),
        words = words.map { it.scaled(factor) },
    )

    private suspend fun recognize(bitmap: Bitmap, rotation: Int): List<OcrLine> {
        val text = try {
            recognizer.process(InputImage.fromBitmap(bitmap, rotation)).await()
        } catch (e: MlKitException) {
            throw OcrUnavailableException(e)
        }
        return text.textBlocks.flatMap { block -> block.lines.mapNotNull { it.toOcrLine() } }
    }

    private fun Text.Line.toOcrLine(): OcrLine? {
        val box = boundingBox ?: return null
        val words = elements.mapNotNull { element ->
            element.boundingBox?.let { OcrLine(element.text, it.left, it.top, it.right, it.bottom, element.confidence, element.angle) }
        }
        return OcrLine(text, box.left, box.top, box.right, box.bottom, confidence, angle, words)
    }

    private suspend fun <T> com.google.android.gms.tasks.Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
        addOnSuccessListener { continuation.resume(it) }
        addOnFailureListener { continuation.resumeWithException(it) }
        addOnCanceledListener { continuation.cancel() }
    }

    companion object {
        /**
         * Lado mayor de la imagen que se entrega al OCR. Basta para letra de 8–10 pt en una hoja y
         * limita la memoria (unos 45 MB en ARGB_8888 en el peor caso) en teléfonos modestos.
         */
        const val MAX_SIDE_PX = 4000

        /** Resolución de referencia para renderizar páginas PDF escaneadas. */
        const val PDF_DPI = 300

        /** Lado mayor de la imagen con la que se lee un diagrama (unos 40 MB en el peor caso). */
        const val MAX_DIAGRAM_SIDE_PX = 3200

        private const val INK_SAMPLE = 40
    }
}
