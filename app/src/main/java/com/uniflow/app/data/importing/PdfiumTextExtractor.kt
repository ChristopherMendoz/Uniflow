package com.uniflow.app.data.importing

import android.content.Context
import android.net.Uri
import com.uniflow.app.core.common.dispatcher.IoDispatcher
import com.uniflow.app.domain.model.ImportErrorCode
import com.uniflow.app.domain.usecase.importing.DocumentValidator
import com.uniflow.app.domain.usecase.importing.PdfPageSource
import com.uniflow.app.domain.usecase.importing.PdfTextExtractor
import com.uniflow.app.domain.usecase.importing.PdfTextReader
import com.uniflow.app.domain.usecase.importing.TextExtraction
import dagger.hilt.android.qualifiers.ApplicationContext
import io.legere.pdfiumandroid.PdfDocument
import io.legere.pdfiumandroid.PdfiumCore
import io.legere.pdfiumandroid.api.PdfPasswordException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import java.io.IOException
import javax.inject.Inject

/**
 * Texto de PDF digitales con PDFium (decisión de #43, IMPORT_PIPELINE §3.1), en el dispositivo y
 * sin red. No escribe el texto en logs ni lo guarda: lo devuelve para la interpretación (#49).
 */
class PdfiumTextExtractor @Inject constructor(
    @ApplicationContext private val context: Context,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : PdfTextExtractor {

    override suspend fun extract(uri: String): TextExtraction = withContext(ioDispatcher) {
        try {
            val descriptor = context.contentResolver.openFileDescriptor(Uri.parse(uri), "r")
                ?: return@withContext TextExtraction.Failure(ImportErrorCode.FILE_NOT_ACCESSIBLE)
            descriptor.use {
                // El tamaño se comprueba aquí si el proveedor no lo informó al elegir el archivo.
                if (it.statSize > DocumentValidator.MAX_PDF_BYTES) return@withContext TextExtraction.Failure(ImportErrorCode.UNSUPPORTED_FORMAT)
                PdfiumCore(context).newDocument(it).use { document -> TextExtraction.Success(PdfTextReader.read(PdfiumPages(document))) }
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
}
