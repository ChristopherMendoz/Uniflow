package com.uniflow.app.data.importing

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import com.uniflow.app.core.common.dispatcher.IoDispatcher
import com.uniflow.app.domain.model.ImportErrorCode
import com.uniflow.app.domain.usecase.importing.CurriculumDiagram
import com.uniflow.app.domain.usecase.importing.DiagramReader
import com.uniflow.app.domain.usecase.importing.DocumentValidator
import com.uniflow.app.domain.usecase.importing.DocumentText
import com.uniflow.app.domain.usecase.importing.OcrPlan
import com.uniflow.app.domain.usecase.importing.PdfChar
import com.uniflow.app.domain.usecase.importing.PdfPageSource
import com.uniflow.app.domain.usecase.importing.PdfTextLayout
import com.uniflow.app.domain.usecase.importing.PdfTextExtractor
import com.uniflow.app.domain.usecase.importing.PdfTextReader
import com.uniflow.app.domain.usecase.importing.TextExtraction
import dagger.hilt.android.qualifiers.ApplicationContext
import io.legere.pdfiumandroid.PdfDocument
import io.legere.pdfiumandroid.PdfPage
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
    private val diagrams: DiagramScanner,
) : PdfTextExtractor {

    override suspend fun extract(uri: String): TextExtraction = withContext(ioDispatcher) {
        try {
            val descriptor = context.contentResolver.openFileDescriptor(Uri.parse(uri), "r")
                ?: return@withContext TextExtraction.Failure(ImportErrorCode.FILE_NOT_ACCESSIBLE)
            descriptor.use {
                // El tamaño se comprueba aquí si el proveedor no lo informó al elegir el archivo.
                if (it.statSize > DocumentValidator.MAX_PDF_BYTES) return@withContext TextExtraction.Failure(ImportErrorCode.UNSUPPORTED_FORMAT)
                PdfiumCore(context).newDocument(it).use { document ->
                    val read = PdfTextReader.read(PdfiumPages(document))
                    val digital = withDigitalDiagrams(document, read)
                    val text = try {
                        withOcr(document, read, digital)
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

    /** Malla en diagrama con texto digital (#124): se lee con ese texto exacto, sin OCR. */
    private suspend fun withDigitalDiagrams(document: PdfDocument, text: DocumentText): DocumentText {
        val found = OcrPlan.digitalDiagramPages(text).mapNotNull { number ->
            coroutineContext.ensureActive()
            digitalDiagram(document, number - 1)?.let { number to it }
        }.toMap()
        return if (found.isEmpty()) text else text.copy(pages = text.pages.map { page -> found[page.number]?.let { page.copy(diagram = it) } ?: page })
    }

    /** OCR de las páginas que lo necesitan según el texto [read]; las que ya tienen diagrama digital no. */
    private suspend fun withOcr(document: PdfDocument, read: DocumentText, digital: DocumentText): DocumentText {
        val numbers = OcrPlan.pagesToRecognize(read) - digital.pages.filter { it.diagram != null }.map { it.number }.toSet()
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

    /**
     * Malla en diagrama de la página [index] leída con su texto digital exacto (#124): caracteres
     * con su caja en PDFium, la página renderizada a la escala del lector y, si cabe, al doble.
     */
    private fun digitalDiagram(document: PdfDocument, index: Int): CurriculumDiagram? {
        val page = checkNotNull(document.openPage(index)) { "Página ilegible" }
        return page.use { p ->
            val widthPt = p.getPageWidthPoint().coerceAtLeast(1)
            val heightPt = p.getPageHeightPoint().coerceAtLeast(1)
            val chars = charsInPoints(p, widthPt, heightPt)
            if (chars.count { !it.char.isWhitespace() } < MIN_DIAGRAM_CHARS) return@use null
            try {
                // Primero a una resolución media, solo para medir la tinta del texto.
                val base = minOf(PROBE_DPI / POINTS_PER_INCH, DiagramScanner.MAX_DIAGRAM_SIDE_PX.toFloat() / maxOf(widthPt, heightPt))
                val probe = renderAt(p, widthPt, heightPt, base)
                val ink = try {
                    diagrams.inkHeight(probe, PdfTextLayout.lines(chars.map { it.scaled(base) }))
                } finally {
                    probe.recycle()
                } ?: return@use null
                var best: CurriculumDiagram? = null
                for (s in 1..2) {
                    val wanted = base * DiagramReader.targetInk(s) / ink
                    val perPoint = minOf(wanted, diagrams.maxSide(s).toFloat() / maxOf(widthPt, heightPt))
                    if (s > 1 && perPoint < wanted * 0.95f) break
                    val bitmap = renderAt(p, widthPt, heightPt, perPoint)
                    try {
                        best = DiagramReader.better(best, diagrams.read(bitmap, PdfTextLayout.lines(chars.map { it.scaled(perPoint) }), 1f, s))
                    } finally {
                        bitmap.recycle()
                    }
                }
                best
            } catch (e: OutOfMemoryError) {
                null
            }
        }
    }

    /**
     * Caracteres de la página con su caja en puntos desde la esquina superior izquierda. Se mapean
     * a un dispositivo virtual de décimas de punto, que resuelve el giro y el recorte de la página.
     */
    private fun charsInPoints(page: PdfPage, widthPt: Int, heightPt: Int): List<PdfChar> {
        val text = page.openTextPage() ?: return emptyList()
        return text.use { t ->
            (0 until t.textPageCountChars()).map { i ->
                val char = t.textPageGetUnicode(i)
                val box = t.textPageGetCharBox(i)
                if (box == null || char.isWhitespace()) return@map PdfChar(' ', 0f, 0f, 0f, 0f, 0f)
                val r = page.mapRectToDevice(0, 0, widthPt * VIRTUAL, heightPt * VIRTUAL, 0, box)
                PdfChar(
                    char = char,
                    left = minOf(r.left, r.right) / VIRTUAL.toFloat(),
                    top = minOf(r.top, r.bottom) / VIRTUAL.toFloat(),
                    right = maxOf(r.left, r.right) / VIRTUAL.toFloat(),
                    bottom = maxOf(r.top, r.bottom) / VIRTUAL.toFloat(),
                    fontSize = t.getFontSize(i).toFloat(),
                )
            }
        }
    }

    private fun PdfChar.scaled(factor: Float) = copy(left = left * factor, top = top * factor, right = right * factor, bottom = bottom * factor)

    /** Página a [perPoint] píxeles por punto, sobre fondo blanco. */
    private fun renderAt(page: PdfPage, widthPt: Int, heightPt: Int, perPoint: Float): Bitmap {
        val width = (widthPt * perPoint).toInt().coerceAtLeast(1)
        val height = (heightPt * perPoint).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE)
        page.renderPageBitmap(bitmap, 0, 0, width, height, renderAnnot = true)
        return bitmap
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

        /** Resolución para medir la tinta del texto antes de leer el diagrama. */
        const val PROBE_DPI = 200f

        /** Con menos caracteres no hay texto para una malla. */
        const val MIN_DIAGRAM_CHARS = 100

        /** Décimas de punto: precisión de las cajas de los caracteres. */
        const val VIRTUAL = 10
    }
}
