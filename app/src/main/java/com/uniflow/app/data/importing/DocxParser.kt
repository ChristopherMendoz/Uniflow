package com.uniflow.app.data.importing

import android.util.Xml
import com.uniflow.app.domain.model.ImportErrorCode
import com.uniflow.app.domain.usecase.importing.DocumentText
import com.uniflow.app.domain.usecase.importing.PageText
import com.uniflow.app.domain.usecase.importing.TextQuality
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipException
import java.util.zip.ZipInputStream

/**
 * Lector de DOCX sin dependencias (decisión de #43, IMPORT_PIPELINE §3): un DOCX es un ZIP y su
 * contenido principal está en `word/document.xml` (WordprocessingML).
 *
 * - **Orden de lectura:** párrafos y tablas tal como aparecen en el cuerpo.
 * - **Tablas:** cada fila es una línea con sus celdas separadas por tabulador (`\t`), para que la
 *   interpretación (#49) conserve las columnas. Las tablas anidadas se aplanan en su celda.
 * - **Páginas:** solo los saltos de página explícitos (`w:br w:type="page"`) y los cambios de
 *   sección; Word no guarda la paginación real.
 * - **Se omiten:** texto borrado con control de cambios (`w:delText`), códigos de campo
 *   (`w:instrText`), encabezados, pies y notas (están en otras partes del ZIP).
 * - **Seguridad:** el analizador no procesa DTD ni entidades externas, y hay límites de entradas y
 *   de tamaño descomprimido contra ZIP malicioso.
 */
internal object DocxParser {
    const val DOCUMENT_ENTRY = "word/document.xml"
    const val MAX_ENTRIES = 2_000
    const val MAX_DOCUMENT_BYTES = 30L * 1024 * 1024

    /** Error de lectura con su código de IMPORT_PIPELINE §9; nunca lleva texto del documento. */
    class DocxException(val code: ImportErrorCode, message: String) : Exception(message)

    fun parse(input: InputStream): DocumentText {
        try {
            ZipInputStream(input.buffered()).use { zip ->
                var entries = 0
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (++entries > MAX_ENTRIES) throw DocxException(ImportErrorCode.CORRUPT_DOCUMENT, "Demasiadas entradas")
                    if (!entry.isDirectory && entry.name == DOCUMENT_ENTRY) {
                        return parseDocumentXml(LimitedInputStream(zip, MAX_DOCUMENT_BYTES))
                    }
                }
            }
        } catch (e: ZipException) {
            throw DocxException(ImportErrorCode.CORRUPT_DOCUMENT, "ZIP no válido")
        }
        throw DocxException(ImportErrorCode.CORRUPT_DOCUMENT, "Sin $DOCUMENT_ENTRY")
    }

    /** Recorre WordprocessingML. Público para las pruebas. */
    fun parseDocumentXml(input: InputStream): DocumentText {
        val parser = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
            setInput(input, null)
        }
        val pages = mutableListOf<String>()
        val page = StringBuilder()
        val paragraph = StringBuilder()
        // Una entrada por tabla abierta: la fila en curso y la celda en curso.
        val rows = ArrayDeque<MutableList<String>>()
        val cells = ArrayDeque<StringBuilder>()
        var inText = false
        var skipDepth = 0
        // Un salto de sección pertenece al párrafo que lo declara: la página cambia al terminarlo.
        var sectionBreakPending = false

        fun currentTarget(): StringBuilder = cells.lastOrNull() ?: page

        fun endParagraph() {
            val text = paragraph.toString().trim()
            paragraph.clear()
            if (text.isEmpty()) return
            val target = currentTarget()
            if (target.isNotEmpty() && target.last() != '\n') target.append(if (cells.isEmpty()) "\n" else " ")
            target.append(text)
        }

        fun newPage() {
            endParagraph()
            if (cells.isEmpty()) {
                pages += page.toString()
                page.clear()
            }
        }

        try {
            while (true) {
                when (parser.next()) {
                    XmlPullParser.END_DOCUMENT -> break
                    XmlPullParser.START_TAG -> {
                        val name = parser.name
                        if (skipDepth > 0) {
                            skipDepth++
                            continue
                        }
                        when (name) {
                            "w:delText", "w:instrText", "w:del" -> skipDepth = 1
                            "w:t" -> inText = true
                            "w:tab" -> paragraph.append(' ')
                            "w:br" -> if (parser.getAttributeValue(null, "w:type") == "page") newPage() else paragraph.append('\n')
                            "w:cr" -> paragraph.append('\n')
                            "w:noBreakHyphen" -> paragraph.append('-')
                            "w:tbl" -> {
                                endParagraph()
                                rows.addLast(mutableListOf())
                            }
                            "w:tr" -> rows.lastOrNull()?.clear()
                            "w:tc" -> cells.addLast(StringBuilder())
                        }
                    }
                    XmlPullParser.TEXT -> if (inText && skipDepth == 0) paragraph.append(parser.text)
                    XmlPullParser.END_TAG -> {
                        if (skipDepth > 0) {
                            skipDepth--
                            continue
                        }
                        when (parser.name) {
                            "w:t" -> inText = false
                            "w:p" -> if (sectionBreakPending) {
                                sectionBreakPending = false
                                newPage()
                            } else {
                                endParagraph()
                            }
                            // Dentro de un párrafo (no el del final del cuerpo) marca un cambio de sección.
                            "w:sectPr" -> if (parser.depth > 3) sectionBreakPending = true
                            "w:tc" -> {
                                endParagraph()
                                val cell = cells.removeLastOrNull()?.toString()?.replace('\n', ' ')?.trim().orEmpty()
                                rows.lastOrNull()?.add(cell)
                            }
                            "w:tr" -> {
                                val cellsOfRow = rows.lastOrNull().orEmpty()
                                if (cellsOfRow.any { it.isNotEmpty() }) {
                                    val line = cellsOfRow.joinToString("\t")
                                    val target = currentTarget()
                                    if (target.isNotEmpty() && target.last() != '\n') target.append(if (cells.isEmpty()) "\n" else " ")
                                    target.append(if (cells.isEmpty()) line else line.replace('\t', ' '))
                                }
                                rows.lastOrNull()?.clear()
                            }
                            "w:tbl" -> rows.removeLastOrNull()
                        }
                    }
                }
            }
        } catch (e: XmlPullParserException) {
            throw DocxException(ImportErrorCode.CORRUPT_DOCUMENT, "XML no válido")
        }
        endParagraph()
        pages += page.toString()
        // Sin saltos explícitos, todo el documento es una «página». Las vacías del final se descartan.
        val texts = pages.map(TextQuality::normalize).dropLastWhile { it.isBlank() }.ifEmpty { listOf("") }
        return DocumentText(texts.size, texts.mapIndexed { i, text -> PageText(i + 1, text, TextQuality.isUseful(text)) })
    }

    /** Corta la lectura si se supera [limit] bytes descomprimidos (ZIP bomb). */
    private class LimitedInputStream(input: InputStream, private val limit: Long) : FilterInputStream(input) {
        private var count = 0L

        override fun read(): Int = super.read().also { if (it >= 0) check(1) }

        override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { if (it > 0) check(it.toLong()) }

        private fun check(n: Long) {
            count += n
            if (count > limit) throw DocxException(ImportErrorCode.UNSUPPORTED_FORMAT, "Documento demasiado grande")
        }

        // No cierra el ZIP: lo cierra quien lo abrió.
        override fun close() = Unit
    }

    /** Para el adaptador: errores de E/S de un ZIP truncado cuentan como documento dañado. */
    fun ioFailure(e: IOException): DocxException = DocxException(ImportErrorCode.CORRUPT_DOCUMENT, e.javaClass.simpleName)
}
