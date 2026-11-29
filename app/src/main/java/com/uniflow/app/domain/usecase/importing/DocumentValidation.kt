package com.uniflow.app.domain.usecase.importing

import com.uniflow.app.domain.model.ImportErrorCode
import javax.inject.Inject

/*
 * Selección y validación del documento (#45, IMPORT_PIPELINE §2, §8 y §9). El archivo llega por
 * Storage Access Framework: la app no pide permisos de almacenamiento. No se copia ni se conserva
 * el original, y nunca se registra su contenido en logs.
 */

enum class DocumentKind { PDF, DOCX, IMAGE }

/**
 * Lo que se sabe del archivo sin leerlo entero.
 * @property header primeros bytes del archivo, para reconocer el formato real por su firma.
 */
class DocumentInfo(
    val displayName: String?,
    val mimeType: String?,
    val sizeBytes: Long?,
    val header: ByteArray,
)

/** Por qué se rechazó; elige el mensaje para el usuario. */
enum class RejectReason {
    NOT_ACCESSIBLE,
    EMPTY,
    TOO_LARGE,

    /** Word 97-2003 (`.doc`): solo se admite `.docx`. */
    LEGACY_WORD,

    /** Ni PDF, ni DOCX, ni JPEG, PNG o WebP. */
    UNKNOWN_FORMAT,

    /** La extensión o el tipo dicen una cosa y el contenido es otra. */
    CONTENT_MISMATCH,
}

sealed interface DocumentCheck {
    data class Valid(val kind: DocumentKind, val displayName: String, val mimeType: String, val sizeBytes: Long?) : DocumentCheck
    data class Rejected(val code: ImportErrorCode, val reason: RejectReason, val maxBytes: Long? = null) : DocumentCheck
}

/** Validación pura: firma del contenido, tipo declarado, extensión y tamaño. */
object DocumentValidator {
    const val MAX_PDF_BYTES = 30L * 1024 * 1024
    const val MAX_DOCX_BYTES = 20L * 1024 * 1024
    const val MAX_IMAGE_BYTES = 20L * 1024 * 1024

    const val MIME_PDF = "application/pdf"
    const val MIME_DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    private const val MIME_DOC = "application/msword"

    /** Tipos que se ofrecen en el selector. */
    val PICKER_MIME_TYPES = arrayOf(MIME_PDF, MIME_DOCX, "image/jpeg", "image/png", "image/webp")

    /** Tipos genéricos que no contradicen ningún formato (p. ej. algunos gestores de archivos). */
    private val GENERIC_MIME = setOf("application/octet-stream", "application/zip", "binary/octet-stream")

    /** Bytes de cabecera necesarios para reconocer todos los formatos. */
    const val HEADER_BYTES = 12

    fun check(info: DocumentInfo): DocumentCheck {
        val size = info.sizeBytes
        if (size == 0L || info.header.isEmpty()) return DocumentCheck.Rejected(ImportErrorCode.CORRUPT_DOCUMENT, RejectReason.EMPTY)
        val name = info.displayName?.trim().orEmpty()
        val extension = name.substringAfterLast('.', "").lowercase()
        val declared = info.mimeType?.lowercase()?.substringBefore(';')?.trim()

        val signature = signatureOf(info.header)
        if (signature == Signature.OLE && (extension == "doc" || declared == MIME_DOC)) {
            return DocumentCheck.Rejected(ImportErrorCode.UNSUPPORTED_FORMAT, RejectReason.LEGACY_WORD)
        }
        val kind = when (signature) {
            Signature.PDF -> DocumentKind.PDF
            Signature.ZIP -> DocumentKind.DOCX.takeIf { extension == "docx" || declared == MIME_DOCX }
            Signature.JPEG, Signature.PNG, Signature.WEBP -> DocumentKind.IMAGE
            Signature.OLE, null -> null
        }
        if (kind == null) {
            // Un ZIP que no se declara DOCX, o un formato desconocido.
            val claimsSupported = declared in PICKER_MIME_TYPES || extension in setOf("pdf", "docx", "jpg", "jpeg", "png", "webp")
            val reason = if (claimsSupported) RejectReason.CONTENT_MISMATCH else RejectReason.UNKNOWN_FORMAT
            val code = if (claimsSupported) ImportErrorCode.CORRUPT_DOCUMENT else ImportErrorCode.UNSUPPORTED_FORMAT
            return DocumentCheck.Rejected(code, reason)
        }
        if (!declaredMatches(kind, declared, extension)) return DocumentCheck.Rejected(ImportErrorCode.CORRUPT_DOCUMENT, RejectReason.CONTENT_MISMATCH)

        val max = maxBytes(kind)
        if (size != null && size > max) return DocumentCheck.Rejected(ImportErrorCode.UNSUPPORTED_FORMAT, RejectReason.TOO_LARGE, max)

        val mime = when (kind) {
            DocumentKind.PDF -> MIME_PDF
            DocumentKind.DOCX -> MIME_DOCX
            DocumentKind.IMAGE -> when (signature) {
                Signature.PNG -> "image/png"
                Signature.WEBP -> "image/webp"
                else -> "image/jpeg"
            }
        }
        return DocumentCheck.Valid(kind, name.ifEmpty { defaultName(kind) }, mime, size)
    }

    /** Límite según el formato; también lo aplicará la lectura si el tamaño no se conocía. */
    fun maxBytes(kind: DocumentKind): Long = when (kind) {
        DocumentKind.PDF -> MAX_PDF_BYTES
        DocumentKind.DOCX -> MAX_DOCX_BYTES
        DocumentKind.IMAGE -> MAX_IMAGE_BYTES
    }

    private fun declaredMatches(kind: DocumentKind, declared: String?, extension: String): Boolean {
        val mimeOk = declared == null || declared in GENERIC_MIME || when (kind) {
            DocumentKind.PDF -> declared == MIME_PDF
            DocumentKind.DOCX -> declared == MIME_DOCX
            DocumentKind.IMAGE -> declared.startsWith("image/")
        }
        val extensionOk = extension.isEmpty() || when (kind) {
            DocumentKind.PDF -> extension == "pdf"
            DocumentKind.DOCX -> extension == "docx"
            DocumentKind.IMAGE -> extension in setOf("jpg", "jpeg", "png", "webp")
        } || extension !in KNOWN_EXTENSIONS // Una extensión ajena (p. ej. «.tmp») no contradice el contenido.
        return mimeOk && extensionOk
    }

    private val KNOWN_EXTENSIONS = setOf("pdf", "docx", "doc", "jpg", "jpeg", "png", "webp", "gif", "txt", "xlsx", "pptx", "zip")

    private fun defaultName(kind: DocumentKind) = when (kind) {
        DocumentKind.PDF -> "documento.pdf"
        DocumentKind.DOCX -> "documento.docx"
        DocumentKind.IMAGE -> "imagen"
    }

    private enum class Signature { PDF, ZIP, JPEG, PNG, WEBP, OLE }

    private fun signatureOf(h: ByteArray): Signature? {
        fun at(i: Int, vararg bytes: Int) = h.size >= i + bytes.size && bytes.indices.all { h[i + it] == bytes[it].toByte() }
        return when {
            at(0, 0x25, 0x50, 0x44, 0x46) -> Signature.PDF // %PDF
            at(0, 0x50, 0x4B, 0x03, 0x04) -> Signature.ZIP
            at(0, 0xFF, 0xD8, 0xFF) -> Signature.JPEG
            at(0, 0x89, 0x50, 0x4E, 0x47) -> Signature.PNG
            at(0, 0x52, 0x49, 0x46, 0x46) && at(8, 0x57, 0x45, 0x42, 0x50) -> Signature.WEBP // RIFF....WEBP
            at(0, 0xD0, 0xCF, 0x11, 0xE0) -> Signature.OLE // Formato de Office 97-2003
            else -> null
        }
    }
}

/** Lee lo mínimo del archivo elegido. `null` si no se puede abrir (permiso revocado, archivo borrado…). */
fun interface DocumentInspector {
    suspend fun inspect(uri: String): DocumentInfo?
}

class CheckImportDocumentUseCase @Inject constructor(
    private val inspector: DocumentInspector,
) {
    suspend operator fun invoke(uri: String): DocumentCheck {
        val info = inspector.inspect(uri) ?: return DocumentCheck.Rejected(ImportErrorCode.FILE_NOT_ACCESSIBLE, RejectReason.NOT_ACCESSIBLE)
        return DocumentValidator.check(info)
    }
}
