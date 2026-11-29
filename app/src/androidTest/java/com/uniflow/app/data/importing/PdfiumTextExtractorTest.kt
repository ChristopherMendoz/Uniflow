package com.uniflow.app.data.importing

import android.content.Context
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.uniflow.app.domain.model.ImportErrorCode
import com.uniflow.app.domain.usecase.importing.TextExtraction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * PDFium en el dispositivo (#46), con PDF de muestra no personales en `androidTest/assets/import`,
 * generados con Ghostscript: un pensum ficticio de dos páginas, uno sin texto, uno con contraseña y
 * uno truncado.
 */
@RunWith(AndroidJUnit4::class)
class PdfiumTextExtractorTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app: Context = instrumentation.targetContext
    private val extractor = PdfiumTextExtractor(app, Dispatchers.IO)

    /** Copia la muestra al almacenamiento privado de la app y devuelve su URI. */
    private fun sample(name: String): String {
        val file = File(app.cacheDir, "muestra-$name")
        instrumentation.context.assets.open("import/$name").use { input -> file.outputStream().use { input.copyTo(it) } }
        return Uri.fromFile(file).toString()
    }

    @Test
    fun pdfDigital_textoPorPagina() = runTest {
        val result = extractor.extract(sample("digital.pdf")) as TextExtraction.Success
        assertEquals(2, result.text.pageCount)
        assertTrue(result.text.pages[0].text.contains("MAT-101"))
        assertTrue(result.text.pages[1].text.contains("Requisito: PRG-101"))
        assertTrue(result.text.pagesNeedingOcr.isEmpty())
    }

    @Test
    fun pdfSinTexto_pareceEscaneado() = runTest {
        val result = extractor.extract(sample("sin-texto.pdf")) as TextExtraction.Success
        assertTrue(result.text.looksScanned)
        assertFalse(result.text.hasUsefulText)
    }

    @Test
    fun pdfProtegido_yDanado_danErroresTipados() = runTest {
        assertEquals(TextExtraction.Failure(ImportErrorCode.PROTECTED_DOCUMENT), extractor.extract(sample("protegido.pdf")))
        assertEquals(TextExtraction.Failure(ImportErrorCode.CORRUPT_DOCUMENT), extractor.extract(sample("danado.pdf")))
        assertEquals(TextExtraction.Failure(ImportErrorCode.FILE_NOT_ACCESSIBLE), extractor.extract(Uri.fromFile(File(app.cacheDir, "no-existe.pdf")).toString()))
    }
}
