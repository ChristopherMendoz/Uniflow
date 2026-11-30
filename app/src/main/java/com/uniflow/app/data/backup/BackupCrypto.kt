package com.uniflow.app.data.backup

import com.uniflow.app.domain.model.BackupProblem
import java.io.EOFException
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/*
 * Cifrado portable y opcional del respaldo (#54, docs/CATALOG_AND_BACKUP.md §7). Solo con la
 * plataforma (javax.crypto), sin Android Keystore: un respaldo cifrado se restaura en cualquier
 * teléfono con la contraseña.
 *
 * - Clave: PBKDF2-HMAC-SHA256 de la contraseña con una sal aleatoria de 16 bytes; 256 bits.
 * - Cada archivo: AES-256-GCM por bloques de 1 MiB. El archivo cifrado empieza con 8 bytes
 *   aleatorios; el nonce de cada bloque son esos 8 bytes más su número (4 bytes). Los datos
 *   asociados de cada bloque son la ruta del archivo, su número y si es el último, así que un
 *   bloque no se puede cambiar de archivo, reordenar ni recortar el final sin que falle.
 * - Comprobador: el manifiesto lleva una frase fija cifrada con la clave. Si no se descifra, la
 *   contraseña es incorrecta (y no el archivo dañado).
 * - Nunca se guarda la contraseña; los parámetros van en `manifest.encryption`.
 */
internal object BackupCrypto {
    const val TYPE = "aes-256-gcm"
    const val KDF = "pbkdf2-hmac-sha256"

    /** Iteraciones al exportar (recomendación OWASP para PBKDF2-HMAC-SHA256). */
    const val ITERATIONS = 600_000

    /** Al leer: fuera de este rango el manifiesto se considera dañado (evita esperas absurdas). */
    val ACCEPTED_ITERATIONS = 100_000..5_000_000

    /** Longitud mínima de la contraseña. */
    const val MIN_PASSWORD_LENGTH = 8

    const val CHUNK = 1024 * 1024
    private const val TAG_BYTES = 16
    private const val PREFIX_BYTES = 8
    private const val SALT_BYTES = 16
    private const val CHECK_PLAINTEXT = "uniflow-backup-check"
    private const val CHECK_PATH = "manifest/check"

    private val random = SecureRandom()

    fun newSalt(): ByteArray = ByteArray(SALT_BYTES).also(random::nextBytes)

    fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int): SecretKey {
        val spec = PBEKeySpec(password, salt, iterations, 256)
        try {
            val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            return SecretKeySpec(bytes, "AES").also { bytes.fill(0) }
        } finally {
            spec.clearPassword()
        }
    }

    /** Parámetros para el manifiesto, con el comprobador de la contraseña. */
    fun encryption(key: SecretKey, salt: ByteArray, iterations: Int): BackupEncryption {
        val check = java.io.ByteArrayOutputStream()
        encrypt(CHECK_PLAINTEXT.byteInputStream(), check, key, CHECK_PATH)
        return BackupEncryption(
            type = TYPE,
            kdf = KDF,
            iterations = iterations,
            salt = Base64.getEncoder().encodeToString(salt),
            check = Base64.getEncoder().encodeToString(check.toByteArray()),
        )
    }

    /**
     * Clave de un respaldo cifrado a partir de su manifiesto y la contraseña. Lanza
     * [BackupFormatException] con `WRONG_PASSWORD` si el comprobador no se descifra, o `CORRUPT`
     * si faltan parámetros o no son válidos.
     */
    fun keyFor(encryption: BackupEncryption, password: CharArray): SecretKey {
        val salt = encryption.salt?.let(::decodeBase64)
        val check = encryption.check?.let(::decodeBase64)
        val iterations = encryption.iterations
        if (encryption.kdf != KDF || salt == null || salt.size < SALT_BYTES || check == null || iterations == null || iterations !in ACCEPTED_ITERATIONS) {
            throw BackupFormatException(BackupProblem.CORRUPT, "Parámetros de cifrado no válidos")
        }
        val key = deriveKey(password, salt, iterations)
        val plain = java.io.ByteArrayOutputStream()
        try {
            decrypt(check.inputStream(), plain, key, CHECK_PATH, limit = 1024)
        } catch (e: BackupFormatException) {
            throw BackupFormatException(BackupProblem.WRONG_PASSWORD, "Contraseña incorrecta")
        }
        if (plain.toString(Charsets.UTF_8.name()) != CHECK_PLAINTEXT) throw BackupFormatException(BackupProblem.WRONG_PASSWORD, "Contraseña incorrecta")
        return key
    }

    /** Cifra [input] en [output] como el archivo [path] del respaldo. */
    fun encrypt(input: InputStream, output: OutputStream, key: SecretKey, path: String) {
        val prefix = ByteArray(PREFIX_BYTES).also(random::nextBytes)
        output.write(prefix)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        var current = readChunk(input)
        var index = 0
        while (true) {
            val next = if (current.size == CHUNK) readChunk(input) else null
            // El último bloque puede ser corto o vacío; se marca para que no se pueda recortar.
            val last = next == null || next.isEmpty()
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BYTES * 8, nonce(prefix, index)))
            cipher.updateAAD(aad(path, index, last))
            output.write(cipher.doFinal(current))
            if (last) return
            current = next!!
            index++
        }
    }

    /** Cifra el archivo [file] en [output]. */
    fun encrypt(file: File, output: OutputStream, key: SecretKey, path: String) = file.inputStream().buffered().use { encrypt(it, output, key, path) }

    /**
     * Descifra [input] (el archivo [path] del respaldo) en [output], sin pasar de [limit] bytes.
     * Lanza [BackupFormatException] `CORRUPT` si un bloque no se autentica o el archivo está cortado.
     */
    fun decrypt(input: InputStream, output: OutputStream, key: SecretKey, path: String, limit: Long) {
        val prefix = ByteArray(PREFIX_BYTES)
        try {
            readFully(input, prefix)
        } catch (e: EOFException) {
            throw BackupFormatException(BackupProblem.CORRUPT, "Archivo cifrado incompleto")
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val size = CHUNK + TAG_BYTES
        var current = readBlock(input, size)
        var index = 0
        var total = 0L
        while (true) {
            val next = if (current.size == size) readBlock(input, size) else ByteArray(0)
            val last = next.isEmpty()
            if (current.size < TAG_BYTES) throw BackupFormatException(BackupProblem.CORRUPT, "Bloque cifrado incompleto")
            val plain = try {
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BYTES * 8, nonce(prefix, index)))
                cipher.updateAAD(aad(path, index, last))
                cipher.doFinal(current)
            } catch (e: AEADBadTagException) {
                throw BackupFormatException(BackupProblem.CORRUPT, "Bloque cifrado alterado")
            } catch (e: GeneralSecurityException) {
                throw BackupFormatException(BackupProblem.CORRUPT, "No se pudo descifrar")
            }
            total += plain.size
            if (total > limit) throw BackupFormatException(BackupProblem.TOO_LARGE, "Archivo demasiado grande")
            output.write(plain)
            if (last) return
            current = next
            index++
        }
    }

    /** Descifra el archivo extraído [file] en su sitio. */
    fun decryptInPlace(file: File, key: SecretKey, path: String, limit: Long) {
        val plain = File(file.path + ".plain")
        try {
            file.inputStream().buffered().use { input -> plain.outputStream().buffered().use { decrypt(input, it, key, path, limit) } }
            if (!file.delete() || !plain.renameTo(file)) throw BackupFormatException(BackupProblem.UNREADABLE, "No se pudo preparar el archivo")
        } finally {
            plain.delete()
        }
    }

    private fun nonce(prefix: ByteArray, index: Int): ByteArray = ByteBuffer.allocate(PREFIX_BYTES + 4).put(prefix).putInt(index).array()

    private fun aad(path: String, index: Int, last: Boolean): ByteArray {
        val name = path.toByteArray(Charsets.UTF_8)
        return ByteBuffer.allocate(name.size + 5).put(name).putInt(index).put(if (last) 1 else 0).array()
    }

    private fun readChunk(input: InputStream): ByteArray = readBlock(input, CHUNK)

    /** Hasta [size] bytes (menos solo al final del flujo). */
    private fun readBlock(input: InputStream, size: Int): ByteArray {
        val buffer = ByteArray(size)
        var filled = 0
        while (filled < size) {
            val read = input.read(buffer, filled, size - filled)
            if (read < 0) break
            filled += read
        }
        return if (filled == size) buffer else buffer.copyOf(filled)
    }

    private fun readFully(input: InputStream, target: ByteArray) {
        var filled = 0
        while (filled < target.size) {
            val read = input.read(target, filled, target.size - filled)
            if (read < 0) throw EOFException()
            filled += read
        }
    }

    private fun decodeBase64(text: String): ByteArray? = try {
        Base64.getDecoder().decode(text)
    } catch (e: IllegalArgumentException) {
        null
    }
}
