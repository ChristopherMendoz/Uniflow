package com.uniflow.app.data.importing

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.domain.model.ImportErrorCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Lectura de DOCX (#48) con el analizador XML de Android (Robolectric) y documentos de muestra ficticios. */
@RunWith(AndroidJUnit4::class)
class DocxParserTest {

    private val ns = """xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main""""

    private fun document(body: String) = """<?xml version="1.0" encoding="UTF-8"?><w:document $ns><w:body>$body</w:body></w:document>"""

    private fun p(text: String) = """<w:p><w:r><w:t xml:space="preserve">$text</w:t></w:r></w:p>"""

    private fun row(vararg cells: String) = "<w:tr>" + cells.joinToString("") { "<w:tc>${p(it)}</w:tc>" } + "</w:tr>"

    private fun docx(vararg entries: Pair<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            entries.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray())
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun parse(body: String) = DocxParser.parse(ByteArrayInputStream(docx("[Content_Types].xml" to "<Types/>", DocxParser.DOCUMENT_ENTRY to document(body))))

    private fun failure(block: () -> Unit): ImportErrorCode {
        try {
            block()
        } catch (e: DocxParser.DocxException) {
            return e.code
        }
        fail("Se esperaba un error tipado")
        error("inalcanzable")
    }

    @Test
    fun muestra_tablasEnOrden_yPaginasPorSalto() {
        val text = javaClass.classLoader!!.getResourceAsStream("import/pensum-prueba.docx").use { DocxParser.parse(it) }
        assertEquals(2, text.pageCount)
        assertEquals(
            listOf("Plan de estudios de prueba", "Semestre I", "Código\tAsignatura\tRequisitos", "MAT-101\tCálculo I\t", "PRG-101\tProgramación I\t"),
            text.pages[0].text.lines(),
        )
        assertEquals(listOf("Semestre II", "MAT-102\tCálculo II\tMAT-101", "PRG-102\tProgramación II\tPRG-101"), text.pages[1].text.lines())
        assertTrue(text.pages.all { it.useful })
    }

    @Test
    fun parrafosDeVariasPiezas_tabuladoresYSaltosDeLinea() {
        val body = """<w:p><w:r><w:t>Cálc</w:t></w:r><w:r><w:t>ulo</w:t><w:tab/><w:t>I</w:t></w:r><w:r><w:br/><w:t>Segunda línea</w:t></w:r></w:p>"""
        assertEquals("Cálculo I\nSegunda línea", parse(body).pages.single().text)
    }

    @Test
    fun controlDeCambiosYCamposOcultos_seOmiten() {
        val body = """<w:p><w:del><w:r><w:delText>Borrado</w:delText></w:r></w:del><w:ins><w:r><w:t>Nuevo</w:t></w:r></w:ins>""" +
            """<w:r><w:instrText> PAGE </w:instrText></w:r><w:r><w:t> texto</w:t></w:r></w:p>"""
        assertEquals("Nuevo texto", parse(body).pages.single().text)
    }

    @Test
    fun saltoDeSeccion_cierraLaPaginaDespuesDeSuParrafo() {
        val body = """<w:p><w:pPr><w:sectPr/></w:pPr><w:r><w:t>Fin de la primera</w:t></w:r></w:p>""" + p("Inicio de la segunda") + "<w:sectPr/>"
        val text = parse(body)
        assertEquals(listOf("Fin de la primera", "Inicio de la segunda"), text.pages.map { it.text })
    }

    @Test
    fun tablaAnidada_seAplanaEnSuCelda_yFilasVaciasSeOmiten() {
        val nested = "<w:tbl>" + row("a", "b") + "</w:tbl>"
        val body = "<w:tbl><w:tr><w:tc>${p("Externa")}$nested</w:tc><w:tc>${p("Otra")}</w:tc></w:tr>" + row("", "") + "</w:tbl>"
        assertEquals("Externa a b\tOtra", parse(body).pages.single().text)
    }

    @Test
    fun documentoSinTexto_noEsUtil() {
        val text = parse("<w:p/><w:sectPr/>")
        assertEquals(1, text.pageCount)
        assertFalse(text.hasUsefulText)
    }

    @Test
    fun archivosDanados_danErroresTipados() {
        assertEquals(ImportErrorCode.CORRUPT_DOCUMENT, failure { DocxParser.parse(ByteArrayInputStream("no es un zip".toByteArray())) })
        assertEquals(ImportErrorCode.CORRUPT_DOCUMENT, failure { DocxParser.parse(ByteArrayInputStream(docx("word/otra.xml" to "<x/>"))) })
        assertEquals(ImportErrorCode.CORRUPT_DOCUMENT, failure { DocxParser.parse(ByteArrayInputStream(docx(DocxParser.DOCUMENT_ENTRY to "<w:document $ns><w:body><w:p>"))) })
    }

    @Test
    fun entidadesExternas_noSeResuelven() {
        val xml = """<?xml version="1.0"?><!DOCTYPE d [<!ENTITY e SYSTEM "file:///etc/hostname">]><w:document $ns><w:body><w:p><w:r><w:t>&e;</w:t></w:r></w:p></w:body></w:document>"""
        val bytes = docx(DocxParser.DOCUMENT_ENTRY to xml)
        val result = runCatching { DocxParser.parse(ByteArrayInputStream(bytes)) }
        // O se rechaza como dañado, o la entidad queda sin expandir: nunca se lee el archivo del sistema.
        result.onSuccess { assertTrue(it.pages.single().text.isBlank()) }
        result.onFailure { assertTrue(it is DocxParser.DocxException) }
    }

    @Test
    fun documentoEnorme_seCortaPorElLimite() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(DocxParser.DOCUMENT_ENTRY))
            val chunk = ByteArray(1024 * 1024) { ' '.code.toByte() }
            repeat((DocxParser.MAX_DOCUMENT_BYTES / chunk.size + 1).toInt()) { zip.write(chunk) }
            zip.closeEntry()
        }
        assertEquals(ImportErrorCode.UNSUPPORTED_FORMAT, failure { DocxParser.parse(ByteArrayInputStream(out.toByteArray())) })
    }
}
