package com.uniflow.app.domain.usecase.importing

import com.uniflow.app.domain.model.ImportErrorCode
import java.io.Closeable
import javax.inject.Inject

/*
 * Texto de un documento, página por página (#46, IMPORT_PIPELINE §3). Es la entrada de la
 * interpretación del pensum (#49). Una página sin texto útil necesita OCR (#47).
 */

/** [number] desde 1. [useful]: tiene texto legible, no solo espacios o restos. */
data class PageText(val number: Int, val text: String, val useful: Boolean)

/**
 * @property pageCount páginas del documento.
 * @property truncated se leyeron solo las primeras [PdfTextReader.MAX_PAGES]: la extracción es parcial.
 */
data class DocumentText(val pageCount: Int, val pages: List<PageText>, val truncated: Boolean = false) {
    val pagesNeedingOcr: List<Int> get() = pages.filter { !it.useful }.map { it.number }
    val hasUsefulText: Boolean get() = pages.any { it.useful }

    /** Ninguna página tiene texto: probablemente es un documento escaneado. */
    val looksScanned: Boolean get() = !hasUsefulText
}

sealed interface TextExtraction {
    data class Success(val text: DocumentText) : TextExtraction
    data class Failure(val code: ImportErrorCode) : TextExtraction
}

/** Heurística de texto útil (pura): suficientes letras y no solo símbolos. */
object TextQuality {
    const val MIN_LETTERS = 20

    fun isUseful(text: String): Boolean {
        val visible = text.count { !it.isWhitespace() }
        val letters = text.count { it.isLetter() }
        return letters >= MIN_LETTERS && letters * 2 >= visible
    }

    /**
     * Une saltos de línea de Windows y quita espacios finales, sin tocar el contenido. Los
     * tabuladores se conservan: separan columnas de tabla, también las vacías del final (#48).
     */
    fun normalize(text: String): String = text.replace("\r\n", "\n").replace('\r', '\n').lines().joinToString("\n") { it.trimEnd(' ') }.trim('\n')
}

/** Páginas de un PDF abierto. Cada página se abre, se lee y se cierra antes de la siguiente. */
interface PdfPageSource : Closeable {
    val pageCount: Int
    fun pageText(index: Int): String
}

/** Lectura por páginas para limitar la memoria (pura sobre [PdfPageSource]). */
object PdfTextReader {
    /** Un pensum ocupa pocas páginas; más allá se marca como parcial. */
    const val MAX_PAGES = 100

    fun read(source: PdfPageSource): DocumentText {
        val count = source.pageCount
        val pages = (0 until minOf(count, MAX_PAGES)).map { index ->
            val text = TextQuality.normalize(source.pageText(index))
            PageText(index + 1, text, TextQuality.isUseful(text))
        }
        return DocumentText(count, pages, truncated = count > MAX_PAGES)
    }
}

/** Extrae el texto de un PDF digital, sin red. Los fallos llevan su código de IMPORT_PIPELINE §9. */
fun interface PdfTextExtractor {
    suspend fun extract(uri: String): TextExtraction
}

/**
 * Extrae el texto de un DOCX (#48), en orden de lectura: párrafos y filas de tabla, con las páginas
 * separadas por los saltos de página explícitos del documento.
 */
fun interface DocxTextExtractor {
    suspend fun extract(uri: String): TextExtraction
}

/** Lee el texto del documento validado (#45): PDF (#46) y DOCX (#48). El OCR de imágenes llega en #47. */
class ReadDocumentTextUseCase @Inject constructor(
    private val pdf: PdfTextExtractor,
    private val docx: DocxTextExtractor,
) {
    suspend operator fun invoke(kind: DocumentKind, uri: String): TextExtraction = when (kind) {
        DocumentKind.PDF -> pdf.extract(uri)
        DocumentKind.DOCX -> docx.extract(uri)
        DocumentKind.IMAGE -> TextExtraction.Failure(ImportErrorCode.UNSUPPORTED_FORMAT)
    }
}
