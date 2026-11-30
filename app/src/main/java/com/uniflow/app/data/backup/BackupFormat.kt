package com.uniflow.app.data.backup

import com.uniflow.app.domain.model.BackupProblem
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.SecretKey

/*
 * Formato 1 del respaldo (docs/CATALOG_AND_BACKUP.md §4.1). No renombrar campos ni rutas: los
 * respaldos ya exportados dejarían de leerse.
 */

internal object BackupFormat {
    const val FORMAT = "uniflow-backup"
    const val VERSION = 1
    const val ENCRYPTION_NONE = "none"

    const val MANIFEST = "manifest.json"
    const val DATABASE = "database/uniflow.db"
    const val PREFERENCES = "metadata/preferences.json"

    /** Rutas que este formato sabe leer; otras entradas se ignoran. */
    val KNOWN_PATHS = setOf(MANIFEST, DATABASE, PREFERENCES)

    // Límites de la restauración (§6): se cuentan al leer, sin confiar en las cabeceras del ZIP.
    const val MAX_ARCHIVE_BYTES = 100L * 1024 * 1024
    const val MAX_TOTAL_UNCOMPRESSED_BYTES = 300L * 1024 * 1024
    const val MAX_SMALL_FILE_BYTES = 64L * 1024
    const val MAX_ENTRIES = 20

    val json = Json {
        ignoreUnknownKeys = true // Versiones posteriores pueden añadir campos.
        encodeDefaults = true
        prettyPrint = true
    }
}

@Serializable
internal data class BackupManifest(
    val format: String,
    val formatVersion: Int,
    val createdAt: String,
    val app: BackupAppInfo,
    val schemaVersion: Int,
    val installationId: String,
    val encryption: BackupEncryption = BackupEncryption(),
    val files: List<BackupFileEntry>,
)

@Serializable
internal data class BackupAppInfo(val versionName: String? = null, val versionCode: Long? = null)

/**
 * Cifrado del respaldo (§7, #54). `none`, o [BackupCrypto.TYPE] con la derivación de la clave
 * ([kdf], [iterations], [salt] en Base64) y el comprobador de la contraseña ([check]). Nunca la
 * contraseña.
 */
@Serializable
internal data class BackupEncryption(
    val type: String = BackupFormat.ENCRYPTION_NONE,
    val kdf: String? = null,
    val iterations: Int? = null,
    val salt: String? = null,
    val check: String? = null,
)

@Serializable
internal data class BackupFileEntry(val path: String, val size: Long, val sha256: String)

/** Solo referencias simples; nunca datos académicos (viven en la base). */
@Serializable
internal data class BackupPreferences(val activeProgramId: String? = null)

/** Error de validación con su causa para el usuario. */
internal class BackupFormatException(val problem: BackupProblem, message: String) : Exception(message)

/** El respaldo está cifrado y no se dio contraseña: hay que pedirla. */
internal class BackupPasswordRequiredException : Exception("Respaldo cifrado")

internal fun File.sha256(): String = inputStream().use { input ->
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    while (true) {
        val read = input.read(buffer)
        if (read < 0) break
        digest.update(buffer, 0, read)
    }
    digest.digest().joinToString("") { "%02x".format(it) }
}

/**
 * Escribe el ZIP con el manifiesto en primer lugar. [files]: ruta en el ZIP → archivo. Con [key],
 * cada archivo se guarda cifrado (el manifiesto no: lleva los parámetros para descifrar).
 */
internal fun writeBackupZip(output: OutputStream, manifest: BackupManifest, files: Map<String, File>, key: SecretKey? = null) {
    ZipOutputStream(output.buffered()).use { zip ->
        zip.putNextEntry(ZipEntry(BackupFormat.MANIFEST))
        zip.write(BackupFormat.json.encodeToString(BackupManifest.serializer(), manifest).toByteArray())
        zip.closeEntry()
        files.forEach { (path, file) ->
            zip.putNextEntry(ZipEntry(path))
            if (key == null) file.inputStream().use { it.copyTo(zip) } else BackupCrypto.encrypt(file, NonClosing(zip), key, path)
            zip.closeEntry()
        }
    }
}

/** Escribe en el ZIP sin cerrarlo al terminar cada archivo. */
private class NonClosing(private val target: OutputStream) : OutputStream() {
    override fun write(b: Int) = target.write(b)
    override fun write(b: ByteArray, off: Int, len: Int) = target.write(b, off, len)
    override fun flush() = target.flush()
    override fun close() = Unit
}

/** Copia [input] a [target] sin superar [limit] bytes. */
internal fun copyLimited(input: InputStream, target: File, limit: Long) {
    target.outputStream().use { out ->
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > limit) throw BackupFormatException(BackupProblem.TOO_LARGE, "Archivo demasiado grande")
            out.write(buffer, 0, read)
        }
    }
}

/**
 * Extrae las entradas conocidas de un ZIP de respaldo en [targetDir] y valida el manifiesto, los
 * tamaños y los hashes. Rechaza rutas peligrosas, entradas repetidas y archivos demasiado grandes.
 */
internal fun readBackupZip(archive: File, targetDir: File, password: CharArray? = null): BackupManifest {
    val extracted = mutableMapOf<String, File>()
    var entries = 0
    var total = 0L
    try {
        ZipInputStream(archive.inputStream().buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entries++
                if (entries > BackupFormat.MAX_ENTRIES) throw BackupFormatException(BackupProblem.TOO_LARGE, "Demasiadas entradas")
                val name = entry.name
                if (name.startsWith("/") || name.startsWith("\\") || name.split('/', '\\').any { it == ".." }) {
                    throw BackupFormatException(BackupProblem.CORRUPT, "Ruta no válida")
                }
                if (entry.isDirectory || name !in BackupFormat.KNOWN_PATHS) continue
                if (name in extracted) throw BackupFormatException(BackupProblem.CORRUPT, "Entrada repetida")
                // Cifrado, un archivo ocupa algo más (8 bytes y 16 por bloque de 1 MiB).
                val limit = if (name == BackupFormat.DATABASE) BackupFormat.MAX_TOTAL_UNCOMPRESSED_BYTES - total else BackupFormat.MAX_SMALL_FILE_BYTES + 64
                val target = File(targetDir, name.replace('/', '_'))
                copyLimited(zip, target, limit)
                total += target.length()
                if (total > BackupFormat.MAX_TOTAL_UNCOMPRESSED_BYTES) throw BackupFormatException(BackupProblem.TOO_LARGE, "Demasiado grande")
                extracted[name] = target
            }
        }
    } catch (e: ZipException) {
        throw BackupFormatException(BackupProblem.CORRUPT, "ZIP no válido")
    }

    val manifestFile = extracted[BackupFormat.MANIFEST] ?: throw BackupFormatException(BackupProblem.NOT_A_BACKUP, "Sin manifiesto")
    val manifest = try {
        BackupFormat.json.decodeFromString(BackupManifest.serializer(), manifestFile.readText())
    } catch (e: IllegalArgumentException) {
        // SerializationException hereda de IllegalArgumentException.
        throw BackupFormatException(BackupProblem.NOT_A_BACKUP, "Manifiesto no válido")
    }
    if (manifest.format != BackupFormat.FORMAT) throw BackupFormatException(BackupProblem.NOT_A_BACKUP, "Formato desconocido")
    if (manifest.formatVersion > BackupFormat.VERSION) throw BackupFormatException(BackupProblem.NEWER_VERSION, "Formato más nuevo")
    if (manifest.formatVersion < 1) throw BackupFormatException(BackupProblem.NOT_A_BACKUP, "Versión de formato no válida")
    if (manifest.files.none { it.path == BackupFormat.DATABASE }) throw BackupFormatException(BackupProblem.NOT_A_BACKUP, "Sin base de datos")
    if (manifest.files.map { it.path }.toSet().size != manifest.files.size) throw BackupFormatException(BackupProblem.CORRUPT, "Archivos repetidos")
    when (manifest.encryption.type) {
        BackupFormat.ENCRYPTION_NONE -> Unit
        BackupCrypto.TYPE -> {
            // Sin contraseña no se toca nada: se pide y se vuelve a leer.
            if (password == null) throw BackupPasswordRequiredException()
            val key = BackupCrypto.keyFor(manifest.encryption, password)
            manifest.files.forEach { declared ->
                val file = extracted[declared.path] ?: throw BackupFormatException(BackupProblem.CORRUPT, "Falta un archivo")
                val limit = if (declared.path == BackupFormat.DATABASE) BackupFormat.MAX_TOTAL_UNCOMPRESSED_BYTES else BackupFormat.MAX_SMALL_FILE_BYTES
                BackupCrypto.decryptInPlace(file, key, declared.path, limit)
            }
        }
        else -> throw BackupFormatException(BackupProblem.ENCRYPTED, "Cifrado no admitido")
    }
    manifest.files.forEach { declared ->
        val file = extracted[declared.path] ?: throw BackupFormatException(BackupProblem.CORRUPT, "Falta un archivo")
        if (file.length() != declared.size || !file.sha256().equals(declared.sha256, ignoreCase = true)) {
            throw BackupFormatException(BackupProblem.CORRUPT, "Hash distinto")
        }
    }
    return manifest
}

/** Archivo extraído por [readBackupZip] para una ruta del ZIP. */
internal fun extractedFile(targetDir: File, path: String) = File(targetDir, path.replace('/', '_'))
