package com.uniflow.app.data.importing

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import com.uniflow.app.core.common.dispatcher.IoDispatcher
import com.uniflow.app.domain.model.ImportErrorCode
import com.uniflow.app.domain.usecase.importing.DocumentText
import com.uniflow.app.domain.usecase.importing.ImageTextExtractor
import com.uniflow.app.domain.usecase.importing.TextExtraction
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import java.io.IOException
import javax.inject.Inject

/**
 * Texto de una foto o imagen del pensum con OCR local (#47). La imagen se reduce a
 * [MlKitOcr.MAX_SIDE_PX] al decodificarla, se amplía si es pequeña (letras demasiado chicas para el
 * OCR) y se endereza según su EXIF (fotos de cámara); si aun así el texto sale de lado, [MlKitOcr]
 * prueba a girarla. No se guarda ni la imagen ni el texto.
 */
class AndroidImageTextExtractor @Inject constructor(
    @ApplicationContext private val context: Context,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val ocr: MlKitOcr,
) : ImageTextExtractor {

    override suspend fun extract(uri: String): TextExtraction = withContext(ioDispatcher) {
        val bitmap = try {
            decode(Uri.parse(uri)) ?: return@withContext TextExtraction.Failure(ImportErrorCode.CORRUPT_DOCUMENT)
        } catch (e: FileNotFoundException) {
            return@withContext TextExtraction.Failure(ImportErrorCode.FILE_NOT_ACCESSIBLE)
        } catch (e: SecurityException) {
            return@withContext TextExtraction.Failure(ImportErrorCode.FILE_NOT_ACCESSIBLE)
        } catch (e: IOException) {
            return@withContext TextExtraction.Failure(ImportErrorCode.CORRUPT_DOCUMENT)
        } catch (e: OutOfMemoryError) {
            return@withContext TextExtraction.Failure(ImportErrorCode.OUT_OF_MEMORY)
        }
        try {
            TextExtraction.Success(DocumentText(pageCount = 1, pages = listOf(ocr.recognizePage(1, bitmap))))
        } catch (e: OcrUnavailableException) {
            TextExtraction.Failure(ImportErrorCode.OCR_UNAVAILABLE)
        } catch (e: OutOfMemoryError) {
            TextExtraction.Failure(ImportErrorCode.OUT_OF_MEMORY)
        } finally {
            bitmap.recycle()
        }
    }

    /** `null` si el contenido no es una imagen decodificable. */
    private fun decode(uri: Uri): Bitmap? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        // Con inJustDecodeBounds, decodeStream devuelve siempre null: solo llena las medidas.
        val stream = resolver.openInputStream(uri) ?: throw FileNotFoundException()
        stream.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MlKitOcr.MAX_SIDE_PX) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) } ?: return null

        val scaled = upscaleSmall(downscale(decoded))
        val degrees = exifRotation(uri)
        if (degrees == 0) return scaled
        val rotated = Bitmap.createBitmap(scaled, 0, 0, scaled.width, scaled.height, Matrix().apply { postRotate(degrees.toFloat()) }, true)
        if (rotated !== scaled) scaled.recycle()
        return rotated
    }

    /**
     * Una imagen pequeña (p. ej. una malla compartida por WhatsApp) tiene letras de unos 7 px, y el
     * OCR necesita unos 16–24 px por letra: se amplía hasta [MIN_OCR_SIDE], como mucho ×[MAX_UPSCALE].
     */
    private fun upscaleSmall(bitmap: Bitmap): Bitmap {
        val side = maxOf(bitmap.width, bitmap.height)
        if (side >= MIN_OCR_SIDE) return bitmap
        val factor = minOf(MIN_OCR_SIDE.toFloat() / side, MAX_UPSCALE, MlKitOcr.MAX_SIDE_PX.toFloat() / side)
        if (factor <= 1f) return bitmap
        val scaled = Bitmap.createScaledBitmap(bitmap, (bitmap.width * factor).toInt(), (bitmap.height * factor).toInt(), true)
        if (scaled !== bitmap) bitmap.recycle()
        return scaled
    }

    /** inSampleSize solo reduce en potencias de dos: el ajuste fino al límite se hace aquí. */
    private fun downscale(bitmap: Bitmap): Bitmap {
        val side = maxOf(bitmap.width, bitmap.height)
        if (side <= MlKitOcr.MAX_SIDE_PX) return bitmap
        val factor = MlKitOcr.MAX_SIDE_PX.toFloat() / side
        val scaled = Bitmap.createScaledBitmap(bitmap, (bitmap.width * factor).toInt().coerceAtLeast(1), (bitmap.height * factor).toInt().coerceAtLeast(1), true)
        if (scaled !== bitmap) bitmap.recycle()
        return scaled
    }

    /** Giro indicado por el EXIF (JPEG y algunos WebP); 0 si no hay o no se puede leer. */
    private fun exifRotation(uri: Uri): Int = try {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            when (ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        } ?: 0
    } catch (e: IOException) {
        0
    }

    private companion object {
        /** Lado mayor mínimo con el que se entrega una imagen al OCR. */
        const val MIN_OCR_SIDE = 3000

        /** Ampliación máxima: más allá solo se agrandan los píxeles borrosos. */
        const val MAX_UPSCALE = 3f
    }
}
