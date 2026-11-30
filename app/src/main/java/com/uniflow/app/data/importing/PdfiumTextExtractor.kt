package com.uniflow.app.data.importing

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.uniflow.app.core.common.dispatcher.IoDispatcher
import com.uniflow.app.domain.model.ImportErrorCode
import com.uniflow.app.domain.usecase.importing.DocumentValidator
import com.uniflow.app.domain.usecase.importing.DocumentText
import com.uniflow.app.domain.usecase.importing.OcrPlan
import com.uniflow.app.domain.usecase.importing.PdfPageSource
import com.uniflow.app.domain.usecase.importing.PdfTextExtractor
import com.uniflow.app.domain.usecase.importing.PdfTextReader
import com.uniflow.app.domain.usecase.importing.TextExtraction
import dagger.hilt.android.qualifiers.ApplicationContext
import io.legere.pdfiumandroid.PdfDocument
import io.legere.pdfiumandroid.PdfiumCore
import io.legere.pdfiumandroid.api.PdfPasswordException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import java.io.FileNotFoundException
import java.io.IOException
import javax.inject.Inject

/**
 * Texto de PDF digitales con PDFium (decisión de #43, IMPORT_PIPELINE §3.1), en el dispositivo y
 * sin red. Las páginas sin texto (escaneadas) o con solo títulos sobre una imagen pasan por OCR
 * local (#47). No escribe el texto en logs ni lo guarda: lo devuelve para la interpretación (#49).
 */
class PdfiumTextExtractor @Inject constructor(
    @ApplicationContext private val context: Context,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val ocr: MlKitOcr,
) : PdfTextExtractor {

    override suspend fun extract(uri: String): TextExtraction = withContext(ioDispatcher) {
        try {
            val descriptor = context.contentResolver.openFileDescriptor(Uri.parse(uri), "r")
                ?: return@withContext TextExtraction.Failure(ImportErrorCode.FILE_NOT_ACCESSIBLE)
            descriptor.use {
                // El tamaño se comprueba aquí si el proveedor no lo informó al elegir el archivo.
                if (it.statSize > DocumentValidator.MAX_PDF_BYTES) return@withContext TextExtraction.Failure(ImportErrorCode.UNSUPPORTED_FORMAT)
                PdfiumCore(context).newDocument(it).use { document ->
                    val digital = PdfTextReader.read(PdfiumPages(document))
                    val text = try {
                        withOcr(document, digital)
                    } catch (e: OcrUnavailableException) {
                        // Sin OCR, el texto digital sigue sirviendo; las páginas sin texto quedan marcadas.
                        if (!digital.hasUsefulText) return@withContext TextExtraction.Failure(ImportErrorCode.OCR_UNAVAILABLE)
                        digital
                    }
                    TextExtraction.Success(text)
                }
            }
        } catch (e: PdfPasswordException) {
            TextExtraction.Failure(ImportErrorCode.PROTECTED_DOCUMENT)
        } catch (e: FileNotFoundException) {
            TextExtraction.Failure(ImportErrorCode.FILE_NOT_ACCESSIBLE)
        } catch (e: SecurityException) {
            TextExtraction.Failure(ImportErrorCode.FILE_NOT_ACCESSIBLE)
        } catch (e: IOException) {
            TextExtraction.Failure(ImportErrorCode.CORRUPT_DOCUMENT)
        } catch (e: IllegalStateException) {
            // Página ilegible dentro de un documento que sí abrió.
            TextExtraction.Failure(ImportErrorCode.CORRUPT_DOCUMENT)
        } catch (e: OutOfMemoryError) {
            TextExtraction.Failure(ImportErrorCode.OUT_OF_MEMORY)
        }
    }

    private suspend fun withOcr(document: PdfDocument, digital: DocumentText): DocumentText {
        val numbers = OcrPlan.pagesToRecognize(digital)
        if (numbers.isEmpty()) return digital
        val recognized = numbers.map { number ->
            coroutineContext.ensureActive()
            val bitmap = render(document, number - 1)
            try {
                ocr.recognizePage(number, bitmap)
            } finally {
                bitmap.recycle()
            }
        }
        return OcrPlan.merge(digital, recognized)
    }

    /** Página a [MlKitOcr.PDF_DPI] sobre fondo blanco, sin pasar de [MlKitOcr.MAX_SIDE_PX]. Una a la vez. */
    private fun render(document: PdfDocument, index: Int): Bitmap {
        val page = checkNotNull(document.openPage(index)) { "Página ilegible" }
        return page.use {
            val widthPt = it.getPageWidthPoint().coerceAtLeast(1)
            val heightPt = it.getPageHeightPoint().coerceAtLeast(1)
            val scale = minOf(MlKitOcr.PDF_DPI / POINTS_PER_INCH, MlKitOcr.MAX_SIDE_PX.toFloat() / maxOf(widthPt, heightPt))
            val width = (widthPt * scale).toInt().coerceAtLeast(1)
            val height = (heightPt * scale).toInt().coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            it.renderPageBitmap(bitmap, 0, 0, width, height, renderAnnot = true)
            bitmap
        }
    }

    private class PdfiumPages(private val document: PdfDocument) : PdfPageSource {
        override val pageCount: Int get() = document.getPageCount()

        override fun pageText(index: Int): String {
            val page = checkNotNull(document.openPage(index)) { "Página ilegible" }
            return page.use {
                val text = checkNotNull(it.openTextPage()) { "Texto ilegible" }
                text.use { t -> t.textPageGetText(0, t.textPageCountChars()).orEmpty() }
            }
        }

        override fun close() = Unit // El documento lo cierra quien lo abrió.
    }

    private companion object {
        const val POINTS_PER_INCH = 72f
    }
}
