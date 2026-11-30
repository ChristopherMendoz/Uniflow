package com.uniflow.app.data.backup

import com.uniflow.app.domain.model.BackupProblem
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import kotlin.random.Random

/** Cifrado portable del respaldo (#54): ida y vuelta, contraseña y manipulación. JVM pura. */
class BackupCryptoTest {

    // Pocas iteraciones en las pruebas de bloques: la derivación no es lo que se prueba ahí.
    private val salt = BackupCrypto.newSalt()
    private val key = BackupCrypto.deriveKey("contraseña".toCharArray(), salt, 1_000)

    private fun encrypt(data: ByteArray, path: String = "database/uniflow.db"): ByteArray =
        ByteArrayOutputStream().also { BackupCrypto.encrypt(ByteArrayInputStream(data), it, key, path) }.toByteArray()

    private fun decrypt(data: ByteArray, path: String = "database/uniflow.db", limit: Long = Long.MAX_VALUE): ByteArray =
        ByteArrayOutputStream().also { BackupCrypto.decrypt(ByteArrayInputStream(data), it, key, path, limit) }.toByteArray()

    private fun problem(block: () -> Unit): BackupProblem = assertThrows(BackupFormatException::class.java) { block() }.problem

    @Test
    fun idaYVuelta_conVariosBloquesYTamanosLimite() {
        listOf(0, 1, BackupCrypto.CHUNK - 1, BackupCrypto.CHUNK, BackupCrypto.CHUNK + 1, 2 * BackupCrypto.CHUNK + 5).forEach { size ->
            val data = Random(size).nextBytes(size)
            val encrypted = encrypt(data)
            assertArrayEquals("Tamaño $size", data, decrypt(encrypted))
        }
    }

    @Test
    fun mismoContenido_cifradoDistintoCadaVez() {
        val data = ByteArray(100) { 1 }
        assertFalse(encrypt(data).contentEquals(encrypt(data)))
    }

    @Test
    fun manipulado_recortado_reordenado_uOtroArchivo_seRechazan() {
        val data = Random(7).nextBytes(2 * BackupCrypto.CHUNK + 10)
        val encrypted = encrypt(data)
        val block = BackupCrypto.CHUNK + 16

        val flipped = encrypted.copyOf().also { it[100] = (it[100] + 1).toByte() }
        assertEquals(BackupProblem.CORRUPT, problem { decrypt(flipped) })

        // Quitar el último bloque: el penúltimo no estaba marcado como último.
        val truncated = encrypted.copyOf(8 + 2 * block)
        assertEquals(BackupProblem.CORRUPT, problem { decrypt(truncated) })

        // Intercambiar los dos primeros bloques.
        val swapped = encrypted.copyOf().also {
            System.arraycopy(encrypted, 8 + block, it, 8, block)
            System.arraycopy(encrypted, 8, it, 8 + block, block)
        }
        assertEquals(BackupProblem.CORRUPT, problem { decrypt(swapped) })

        // El mismo contenido presentado como otro archivo del respaldo.
        assertEquals(BackupProblem.CORRUPT, problem { decrypt(encrypted, path = "metadata/preferences.json") })
        assertEquals(BackupProblem.CORRUPT, problem { decrypt(ByteArray(4)) })
    }

    @Test
    fun limiteDeTamano_alDescifrar() {
        val encrypted = encrypt(ByteArray(5000))
        assertEquals(BackupProblem.TOO_LARGE, problem { decrypt(encrypted, limit = 4000) })
    }

    @Test
    fun comprobador_distingueContrasenaIncorrecta() {
        val encryption = BackupCrypto.encryption(key, salt, 1_000).copy(iterations = BackupCrypto.ACCEPTED_ITERATIONS.first)
        // Con las iteraciones del manifiesto (distintas a las de la clave) la clave no coincide.
        assertEquals(BackupProblem.WRONG_PASSWORD, problem { BackupCrypto.keyFor(encryption, "contraseña".toCharArray()) })

        val realSalt = BackupCrypto.newSalt()
        val realKey = BackupCrypto.deriveKey("contraseña".toCharArray(), realSalt, BackupCrypto.ACCEPTED_ITERATIONS.first)
        val real = BackupCrypto.encryption(realKey, realSalt, BackupCrypto.ACCEPTED_ITERATIONS.first)
        assertArrayEquals(realKey.encoded, BackupCrypto.keyFor(real, "contraseña".toCharArray()).encoded)
        assertEquals(BackupProblem.WRONG_PASSWORD, problem { BackupCrypto.keyFor(real, "otra".toCharArray()) })
        assertEquals("Sin la contraseña en el manifiesto", false, real.toString().contains("contraseña"))
    }

    @Test
    fun parametrosNoValidos_sonUnArchivoDanado() {
        val real = BackupCrypto.encryption(key, salt, 1_000)
        listOf(
            real.copy(kdf = "otro"),
            real.copy(salt = "no es base64!"),
            real.copy(salt = null),
            real.copy(check = null),
            real.copy(iterations = 10),
            real.copy(iterations = Int.MAX_VALUE),
        ).forEach { broken -> assertEquals(BackupProblem.CORRUPT, problem { BackupCrypto.keyFor(broken, "contraseña".toCharArray()) }) }
    }

    @Test
    fun nonceDeCadaBloque_incluyeSuNumero() {
        // Dos bloques con el mismo contenido no dan el mismo cifrado.
        val encrypted = encrypt(ByteArray(2 * BackupCrypto.CHUNK))
        val block = BackupCrypto.CHUNK + 16
        val first = ByteBuffer.wrap(encrypted, 8, 32).let { ByteArray(32).also { b -> it.get(b) } }
        val second = ByteBuffer.wrap(encrypted, 8 + block, 32).let { ByteArray(32).also { b -> it.get(b) } }
        assertFalse(first.contentEquals(second))
    }
}
