package com.uniflow.app.prototype

import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import io.legere.pdfiumandroid.PdfiumCore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * PROTOTIPO #43 (no fusionar). Lee un PDF digital con PDFium o una imagen con ML Kit (modelo
 * incluido) y muestra el texto y el tiempo. Sirve para verificar en el teléfono, en modo avión,
 * que ambos funcionan sin red. No guarda nada ni escribe el contenido en logs.
 */
class ImportPrototypeActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            UniFlowTheme {
                var output by rememberSaveable { mutableStateOf("Elige un PDF digital o una foto de un pensum.\nPrueba también en modo avión.") }
                val scope = rememberCoroutineScope()
                val run: (String, suspend () -> String) -> Unit = { label, block ->
                    output = "$label…"
                    scope.launch {
                        val start = SystemClock.elapsedRealtime()
                        output = try {
                            val text = block()
                            "$label: ${SystemClock.elapsedRealtime() - start} ms, ${text.length} caracteres\n\n${text.take(4000)}"
                        } catch (e: Exception) {
                            "$label falló: ${e.javaClass.simpleName}: ${e.message}"
                        }
                    }
                }
                val pickPdf = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                    uri?.let { run("PDF (PDFium)") { readPdf(it) } }
                }
                val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                    uri?.let { run("OCR (ML Kit)") { recognize(it) } }
                }
                Scaffold { padding ->
                    Column(
                        Modifier.fillMaxSize().padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("Prototipo #43: extracción local", style = MaterialTheme.typography.titleLarge)
                        Button(onClick = { pickPdf.launch(arrayOf("application/pdf")) }, modifier = Modifier.fillMaxWidth()) { Text("Leer PDF digital") }
                        Button(onClick = { pickImage.launch(arrayOf("image/*")) }, modifier = Modifier.fillMaxWidth()) { Text("OCR de una imagen") }
                        SelectionContainer { Text(output, style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
        }
    }

    private suspend fun readPdf(uri: Uri): String = withContext(Dispatchers.IO) {
        val descriptor = checkNotNull(contentResolver.openFileDescriptor(uri, "r")) { "No se pudo abrir" }
        PdfiumCore(this@ImportPrototypeActivity).newDocument(descriptor).use { document ->
            buildString {
                for (index in 0 until document.getPageCount()) {
                    checkNotNull(document.openPage(index)) { "Página ilegible" }.use { page ->
                        checkNotNull(page.openTextPage()) { "Sin texto" }.use { text ->
                            append("--- Página ${index + 1} ---\n")
                            append(text.textPageGetText(0, text.textPageCountChars()).orEmpty())
                            append('\n')
                        }
                    }
                }
            }
        }
    }

    private suspend fun recognize(uri: Uri): String {
        val image = withContext(Dispatchers.IO) { InputImage.fromFilePath(this@ImportPrototypeActivity, uri) }
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return try {
            suspendCancellableCoroutine { continuation ->
                recognizer.process(image)
                    .addOnSuccessListener { continuation.resume(it.text) }
                    .addOnFailureListener { continuation.resumeWithException(it) }
            }
        } finally {
            recognizer.close()
        }
    }
}
