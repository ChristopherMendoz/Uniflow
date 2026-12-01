package com.uniflow.app.data.backup

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.uniflow.app.core.database.AppDatabase
import com.uniflow.app.core.database.DatabaseMigrations
import com.uniflow.app.domain.model.AttemptStatus
import com.uniflow.app.domain.model.BackupExportResult
import com.uniflow.app.domain.model.BackupInspection
import com.uniflow.app.domain.model.BackupProblem
import com.uniflow.app.domain.model.ProgramStatus
import com.uniflow.app.domain.model.RestoreOutcome
import com.uniflow.app.domain.usecase.record.AttemptInput
import com.uniflow.app.testing.CurriculumTestEnvironment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Respaldo y restauración (#52, #53) con una base Room real en archivo (Robolectric). */
@RunWith(AndroidJUnit4::class)
class LocalBackupRepositoryTest {

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val paths = BackupPaths(context)
    private lateinit var env: CurriculumTestEnvironment
    private lateinit var repository: LocalBackupRepository

    @Before
    fun setUp() = runTest {
        cleanFiles()
        env = CurriculumTestEnvironment(fileDatabase = true)
        repository = newRepository(env)
        env.createProfileAndProgram("prog")
        env.selectProgram("prog")
        val version = env.adoptEmptyCurriculum("prog")
        val s1 = env.period(version, "Semestre 1")
        val placement = env.subject(version, s1, "Programación I")
        val subjectId = env.curricula.getPlacedSubject(placement)!!.subject.id
        env.registerAttempt("prog", subjectId, AttemptInput(status = AttemptStatus.PASSED))
    }

    @After
    fun tearDown() {
        runCatching { env.close() }
        cleanFiles()
    }

    private fun cleanFiles() {
        SqliteFiles.deleteAll(paths.liveDb)
        SqliteFiles.deleteAll(paths.pendingDb)
        paths.restoreDir.deleteRecursively()
        paths.stateFile.parentFile?.deleteRecursively()
    }

    private fun newRepository(environment: CurriculumTestEnvironment) =
        LocalBackupRepository(context, environment.database, environment.preferences, Dispatchers.IO, environment.clock)

    private suspend fun exportBytes(): ByteArray {
        val output = ByteArrayOutputStream()
        val result = repository.exportTo({ output }, { ByteArrayInputStream(output.toByteArray()) })
        assertTrue("Exporta: $result", result is BackupExportResult.Success)
        return output.toByteArray()
    }

    private suspend fun inspect(bytes: ByteArray) = repository.inspectFrom { ByteArrayInputStream(bytes) }

    /** Cuenta filas en la base activa abriéndola de nuevo, como tras reiniciar la app. */
    private fun countLive(table: String): Int {
        val db = Room.databaseBuilder(context, AppDatabase::class.java, AppDatabase.NAME).addMigrations(*DatabaseMigrations.ALL).build()
        return try {
            db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM $table").use { it.moveToFirst(); it.getInt(0) }
        } finally {
            db.close()
        }
    }

    /** Simula el reinicio: se cierra Room y se aplica lo pendiente antes de volver a abrirla. */
    private fun restart(): RestoreOutcome? {
        env.database.close()
        return PendingRestoreApplier(paths).apply()
    }

    @Test
    fun exportarYRestaurar_reemplazaTodo_yPermiteVolverAtras() = runTest {
        val bytes = exportBytes()
        assertTrue(repository.observeStatus().first().lastBackupAt != null)
        env.createProfileAndProgram("otro", "Otro programa")

        val inspection = inspect(bytes) as BackupInspection.Ready
        assertEquals(1, inspection.summary.programs)
        assertEquals(1, inspection.summary.attempts)
        assertEquals(AppDatabase.VERSION, inspection.summary.schemaVersion)
        assertTrue(repository.confirmRestore())

        assertEquals(RestoreOutcome.RESTORED, restart())
        assertEquals("Reemplaza todo: el programa creado después desaparece", 1, countLive("student_program"))
        assertEquals(1, countLive("course_attempt"))

        // Volver atrás recupera los dos programas.
        env = CurriculumTestEnvironment(fileDatabase = true)
        repository = newRepository(env)
        assertEquals(RestoreOutcome.RESTORED, repository.consumeOutcome())
        assertNull("Se informa una sola vez", repository.consumeOutcome())
        assertTrue(repository.observeStatus().first().canUndoRestore)
        assertEquals(2, (repository.inspectUndo() as BackupInspection.Ready).summary.programs)
        assertTrue(repository.confirmRestore())
        assertEquals(RestoreOutcome.UNDONE, restart())
        assertEquals(2, countLive("student_program"))
    }

    @Test
    fun archivoDanado_seRechazaSinTocarLosDatos() = runTest {
        val bytes = exportBytes()
        val damaged = bytes.copyOf().also { it[it.size / 2] = (it[it.size / 2] + 1).toByte() }
        val result = inspect(damaged)
        assertEquals(BackupInspection.Invalid(BackupProblem.CORRUPT), result)
        assertFalse("Nada preparado", repository.confirmRestore())
        assertFalse(paths.pendingDb.exists())
        assertEquals(1, env.programs.observePrograms("perfil", ProgramStatus.ACTIVE).first().size)
    }

    @Test
    fun archivoAjeno_oRutaPeligrosa_seRechazan() = runTest {
        assertEquals(BackupInspection.Invalid(BackupProblem.NOT_A_BACKUP), inspect("no soy un zip".toByteArray()))
        val evil = zip("../manifest.json" to "{}".toByteArray())
        assertEquals(BackupInspection.Invalid(BackupProblem.CORRUPT), inspect(evil))
    }

    @Test
    fun formatoMasNuevo_oCifrado_seRechazan() = runTest {
        val bytes = exportBytes()
        assertEquals(BackupInspection.Invalid(BackupProblem.NEWER_VERSION), inspect(rewriteManifest(bytes) { it.copy(formatVersion = 2) }))
        assertEquals(BackupInspection.Invalid(BackupProblem.NEWER_VERSION), inspect(rewriteManifest(bytes) { it.copy(schemaVersion = AppDatabase.VERSION + 1) }))
        assertEquals(
            "Un método de cifrado desconocido",
            BackupInspection.Invalid(BackupProblem.ENCRYPTED),
            inspect(rewriteManifest(bytes) { it.copy(encryption = BackupEncryption("otro-cifrado")) }),
        )
    }

    // ---- Respaldo cifrado (#54) ----

    private suspend fun exportEncrypted(password: String): ByteArray {
        val output = ByteArrayOutputStream()
        val result = repository.exportTo({ output }, { ByteArrayInputStream(output.toByteArray()) }, password.toCharArray())
        assertTrue("Exporta cifrado: $result", result is BackupExportResult.Success)
        return output.toByteArray()
    }

    private suspend fun inspect(bytes: ByteArray, password: String) = repository.inspectFrom(password.toCharArray()) { ByteArrayInputStream(bytes) }

    @Test
    fun cifrado_seRestauraConLaContrasena_yNoGuardaDatosLegibles() = runTest {
        val bytes = exportEncrypted("contraseña de prueba")
        // Ni la base ni la contraseña aparecen en claro dentro del archivo.
        val text = String(bytes, Charsets.ISO_8859_1)
        assertFalse(text.contains("SQLite format 3"))
        assertFalse(text.contains("contraseña de prueba"))
        assertTrue(text.contains(BackupCrypto.TYPE))

        assertEquals("Sin contraseña se pide", BackupInspection.NeedsPassword, inspect(bytes))
        assertFalse(paths.pendingDb.exists())

        // Como en otro teléfono: otra instalación, solo con el archivo y la contraseña.
        env.createProfileAndProgram("otro", "Otro programa")
        val ready = inspect(bytes, "contraseña de prueba") as BackupInspection.Ready
        assertEquals(1, ready.summary.programs)
        assertTrue(repository.confirmRestore())
        assertEquals(RestoreOutcome.RESTORED, restart())
        assertEquals(1, countLive("student_program"))
    }

    @Test
    fun cifrado_contrasenaIncorrecta_noTocaLosDatos() = runTest {
        val bytes = exportEncrypted("contraseña de prueba")
        assertEquals(BackupInspection.Invalid(BackupProblem.WRONG_PASSWORD), inspect(bytes, "otra contraseña"))
        assertFalse("Nada preparado", repository.confirmRestore())
        assertFalse(paths.pendingDb.exists())
        assertEquals(1, env.programs.observePrograms("perfil", ProgramStatus.ACTIVE).first().size)
    }

    @Test
    fun cifrado_manipulado_seRechaza() = runTest {
        val bytes = exportEncrypted("contraseña de prueba")
        // Cambiar un byte de la base cifrada: no se autentica.
        val damaged = rewriteEntry(bytes, BackupFormat.DATABASE) { it.copyOf().also { b -> b[b.size / 2] = (b[b.size / 2] + 1).toByte() } }
        assertEquals(BackupInspection.Invalid(BackupProblem.CORRUPT), inspect(damaged, "contraseña de prueba"))
        // Bajar las iteraciones del manifiesto: la clave cambia y la contraseña ya no abre nada.
        val weaker = rewriteManifest(bytes) { it.copy(encryption = it.encryption.copy(iterations = BackupCrypto.ACCEPTED_ITERATIONS.first)) }
        assertEquals(BackupInspection.Invalid(BackupProblem.WRONG_PASSWORD), inspect(weaker, "contraseña de prueba"))
        // Parámetros imposibles: dañado.
        val broken = rewriteManifest(bytes) { it.copy(encryption = it.encryption.copy(salt = null)) }
        assertEquals(BackupInspection.Invalid(BackupProblem.CORRUPT), inspect(broken, "contraseña de prueba"))
        assertFalse(paths.pendingDb.exists())
    }

    @Test
    fun respaldoDeEsquemaAnterior_seMigraAlRestaurar() = runTest {
        restaurarRespaldoDeVersion(14)
        assertEquals(1, countLive("student_program"))
    }

    /** Regresión (#58): un respaldo de cualquier versión publicada se restaura y se migra a la actual. */
    @Test
    fun respaldosDeCadaVersionAnterior_seRestauranYSeMigran() = runTest {
        for (version in 1 until AppDatabase.VERSION) {
            restaurarRespaldoDeVersion(version)
            assertEquals("v$version: el perfil sobrevive", 1, countLive("student_profile"))
            // Cada vuelta parte de una base limpia, como una instalación nueva.
            setUp()
        }
    }

    /** Crea una base en [version], la empaqueta como respaldo antiguo y la restaura tras "reiniciar". */
    private suspend fun restaurarRespaldoDeVersion(version: Int) {
        val oldName = "respaldo-antiguo-$version.db"
        helper.createDatabase(oldName, version).apply {
            execSQL("INSERT INTO student_profile (id, display_name, created_at, updated_at) VALUES ('perfil-1', 'Estudiante', 1000, 2000)")
            if (version >= 14) {
                execSQL(
                    "INSERT INTO student_program (id, student_id, custom_program_name, study_mode, status, start_date, " +
                        "expected_end_date, created_at, updated_at, day_shift, university_id, faculty_id, academic_program_id) " +
                        "VALUES ('prog-1', 'perfil-1', 'Programa', 'saturday', 'active', NULL, NULL, 3000, 3000, NULL, NULL, NULL, NULL)",
                )
            }
            close()
        }
        val oldDb = context.getDatabasePath(oldName)
        SqliteFiles.consolidate(oldDb)
        val manifest = BackupManifest(
            format = BackupFormat.FORMAT,
            formatVersion = 1,
            createdAt = "2026-01-01T00:00:00Z",
            app = BackupAppInfo("0.0.1", 1),
            schemaVersion = version,
            installationId = "otra-instalacion",
            files = listOf(BackupFileEntry(BackupFormat.DATABASE, oldDb.length(), oldDb.sha256())),
        )
        val output = ByteArrayOutputStream()
        writeBackupZip(output, manifest, mapOf(BackupFormat.DATABASE to oldDb))
        SqliteFiles.deleteAll(oldDb)

        val inspection = inspect(output.toByteArray()) as BackupInspection.Ready
        assertEquals(version, inspection.summary.schemaVersion)
        assertTrue(repository.confirmRestore())
        assertEquals(RestoreOutcome.RESTORED, restart())
        assertEquals("Migrada a la versión actual", AppDatabase.VERSION, SqliteFiles.quickCheck(paths.liveDb))
    }

    @Test
    fun baseRestauradaDanada_vuelveALaAnterior() = runTest {
        assertTrue(inspect(exportBytes()) is BackupInspection.Ready)
        assertTrue(repository.confirmRestore())
        paths.pendingDb.writeText("no es una base SQLite")
        assertEquals(RestoreOutcome.FAILED, restart())
        assertEquals("Los datos siguen como estaban", 1, countLive("course_attempt"))
        assertFalse(paths.pendingDb.exists())
    }

    @Test
    fun preparadaSinConfirmar_seDescartaAlArrancar() = runTest {
        assertTrue(inspect(exportBytes()) is BackupInspection.Ready)
        assertTrue(paths.pendingDb.exists())
        assertNull(restart())
        assertFalse(paths.pendingDb.exists())
        assertEquals(1, countLive("student_program"))
    }

    private fun zip(vararg entries: Pair<String, ByteArray>): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            entries.forEach { (name, data) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(data)
                zip.closeEntry()
            }
        }
        return output.toByteArray()
    }

    /** Copia el ZIP cambiando solo los bytes de la entrada [path]. */
    private fun rewriteEntry(bytes: ByteArray, path: String, transform: (ByteArray) -> ByteArray): ByteArray {
        val entries = mutableListOf<Pair<String, ByteArray>>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val data = zip.readBytes()
                entries += entry.name to if (entry.name == path) transform(data) else data
            }
        }
        return zip(*entries.toTypedArray())
    }

    /** Copia el ZIP cambiando solo el manifiesto. */
    private fun rewriteManifest(bytes: ByteArray, transform: (BackupManifest) -> BackupManifest): ByteArray {
        val entries = mutableListOf<Pair<String, ByteArray>>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val data = zip.readBytes()
                entries += entry.name to if (entry.name == BackupFormat.MANIFEST) {
                    val manifest = BackupFormat.json.decodeFromString(BackupManifest.serializer(), String(data))
                    BackupFormat.json.encodeToString(BackupManifest.serializer(), transform(manifest)).toByteArray()
                } else {
                    data
                }
            }
        }
        return zip(*entries.toTypedArray())
    }
}
