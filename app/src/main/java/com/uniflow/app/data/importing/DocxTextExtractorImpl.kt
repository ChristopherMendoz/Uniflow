package com.uniflow.app.data.importing

import android.content.Context
import android.net.Uri
import com.uniflow.app.core.common.dispatcher.IoDispatcher
import com.uniflow.app.domain.model.ImportErrorCode
import com.uniflow.app.domain.usecase.importing.DocxTextExtractor
import com.uniflow.app.domain.usecase.importing.TextExtraction
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import java.io.IOException
import javax.inject.Inject

/** Abre el DOCX por SAF y lo lee con [DocxParser], en el dispositivo y sin red. No guarda ni registra el texto. */
class AndroidDocxTextExtractor @Inject constructor(
    @ApplicationContext private val context: Context,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : DocxTextExtractor {

    override suspend fun extract(uri: String): TextExtraction = withContext(ioDispatcher) {
        try {
            val input = context.contentResolver.openInputStream(Uri.parse(uri))
                ?: return@withContext TextExtraction.Failure(ImportErrorCode.FILE_NOT_ACCESSIBLE)
            input.use { TextExtraction.Success(DocxParser.parse(it)) }
        } catch (e: DocxParser.DocxException) {
            TextExtraction.Failure(e.code)
        } catch (e: FileNotFoundException) {
            TextExtraction.Failure(ImportErrorCode.FILE_NOT_ACCESSIBLE)
        } catch (e: SecurityException) {
            TextExtraction.Failure(ImportErrorCode.FILE_NOT_ACCESSIBLE)
        } catch (e: IOException) {
            TextExtraction.Failure(DocxParser.ioFailure(e).code)
        } catch (e: OutOfMemoryError) {
            TextExtraction.Failure(ImportErrorCode.OUT_OF_MEMORY)
        }
    }
}
