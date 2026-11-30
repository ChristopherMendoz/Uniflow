package com.uniflow.app.data.importing

import android.graphics.Bitmap
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.uniflow.app.domain.usecase.importing.OcrLayout
import com.uniflow.app.domain.usecase.importing.OcrLine
import com.uniflow.app.domain.usecase.importing.PageText
import kotlinx.coroutines.suspendCancellableCoroutine
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** El motor de OCR no está disponible en este dispositivo (`OCR_UNAVAILABLE`). */
class OcrUnavailableException(cause: Throwable) : Exception("OCR no disponible", cause)

/**
 * OCR local con ML Kit Text Recognition v2 y el modelo incluido en la app (#43, #47,
 * IMPORT_PIPELINE §4): funciona sin conexión desde el primer uso y la imagen no sale del
 * teléfono. No escribe el texto reconocido en logs.
 */
@Singleton
class MlKitOcr @Inject constructor(private val diagrams: DiagramScanner) {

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
        val diagram = if (bestRotation == 0) diagrams.scan(bitmap, best) else null
        return OcrLayout.page(number, best, diagram)
    }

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
    }
}
