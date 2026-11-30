package com.uniflow.app.data.importing

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.uniflow.app.core.common.dispatcher.IoDispatcher
import com.uniflow.app.domain.usecase.importing.DocumentInfo
import com.uniflow.app.domain.usecase.importing.DocumentInspector
import com.uniflow.app.domain.usecase.importing.DocumentValidator
import com.uniflow.app.domain.usecase.importing.DocxTextExtractor
import com.uniflow.app.domain.usecase.importing.ImageTextExtractor
import com.uniflow.app.domain.usecase.importing.PdfTextExtractor
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import java.io.IOException
import javax.inject.Inject

/**
 * Lee nombre, tipo, tamaño y los primeros bytes de un archivo elegido con SAF. No copia el archivo
 * ni guarda su contenido, y no registra nada en logs.
 */
class AndroidDocumentInspector @Inject constructor(
    @ApplicationContext private val context: Context,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : DocumentInspector {

    override suspend fun inspect(uri: String): DocumentInfo? = withContext(ioDispatcher) {
        val parsed = Uri.parse(uri)
        val resolver = context.contentResolver
        try {
            var name: String? = null
            var size: Long? = null
            resolver.query(parsed, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIndex >= 0 && !cursor.isNull(nameIndex)) name = cursor.getString(nameIndex)
                    if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) size = cursor.getLong(sizeIndex)
                }
            }
            val header = resolver.openInputStream(parsed)?.use { input ->
                val buffer = ByteArray(DocumentValidator.HEADER_BYTES)
                var read = 0
                while (read < buffer.size) {
                    val n = input.read(buffer, read, buffer.size - read)
                    if (n < 0) break
                    read += n
                }
                buffer.copyOf(read)
            } ?: return@withContext null
            DocumentInfo(name, resolver.getType(parsed), size, header)
        } catch (e: SecurityException) {
            null
        } catch (e: FileNotFoundException) {
            null
        } catch (e: IOException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class ImportingModule {
    @Binds
    abstract fun bindDocumentInspector(inspector: AndroidDocumentInspector): DocumentInspector

    @Binds
    abstract fun bindPdfTextExtractor(extractor: PdfiumTextExtractor): PdfTextExtractor

    @Binds
    abstract fun bindDocxTextExtractor(extractor: AndroidDocxTextExtractor): DocxTextExtractor

    @Binds
    abstract fun bindImageTextExtractor(extractor: AndroidImageTextExtractor): ImageTextExtractor
}
